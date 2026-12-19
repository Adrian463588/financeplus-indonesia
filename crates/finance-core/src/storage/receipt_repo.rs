use super::MobileStore;
use super::schema::{insert_journal, record_audit};
use crate::domain::{
    CoreError, CoreResult, JournalDraft, JournalStatus, PostingLine, WorkspaceMode, validate_date,
};
use crate::personal_finance::{
    BucketType, SyncState, compute_bps, parse_anchor_date, resolve_payday_cycle,
};
use crate::receipt_ai::{
    AiInsightCard, AiInsightKind, AiInsightSeverity, BucketSplitTotal, DuplicateMatch,
    ExtractedReceiptDto, FeeBreakdown, MerchantCorrectionRule, MonthlyFinancialFacts,
    ReceiptImpactPreview, ReceiptLineItemRecord, ReceiptMathStatus, ReceiptQueueItem,
    ReceiptQueueStatus, ReceiptRecord, ReceiptServiceType, ReceiptSource, ReceiptTxType,
    build_grounded_ai_insights, is_duplicate_receipt, normalize_merchant_key,
    parse_indonesian_receipt, validate_receipt_math,
};
use chrono::{NaiveDate, NaiveDateTime, NaiveTime, TimeZone, Utc};
use rusqlite::{OptionalExtension, TransactionBehavior, params};
use std::collections::BTreeMap;
use uuid::Uuid;

fn compute_occurred_epoch_ms(date: &str, time: Option<&str>) -> i64 {
    let Ok(d) = NaiveDate::parse_from_str(date, "%Y-%m-%d") else {
        return 0;
    };
    let t = time
        .and_then(|s| NaiveTime::parse_from_str(s, "%H:%M").ok())
        .unwrap_or_else(|| NaiveTime::from_hms_opt(12, 0, 0).unwrap_or_default());
    let dt = NaiveDateTime::new(d, t);
    // Offset WIB (+07:00) normalized to UTC epoch ms
    Utc.from_utc_datetime(&dt).timestamp_millis() - 7 * 3600 * 1000
}

impl MobileStore {
    pub fn list_merchant_rules(
        &self,
        workspace_id: &str,
    ) -> CoreResult<Vec<MerchantCorrectionRule>> {
        let mut stmt = self.db.prepare(
            "SELECT id,workspace_id,merchant_pattern,item_keyword,target_category_code,target_bucket,hit_count,updated_at_epoch_ms,sync_state
             FROM merchant_correction_rules
             WHERE workspace_id=?1
             ORDER BY hit_count DESC, updated_at_epoch_ms DESC",
        )?;
        let rows = stmt
            .query_map([workspace_id], |r| {
                Ok(MerchantCorrectionRule {
                    id: r.get(0)?,
                    workspace_id: r.get(1)?,
                    merchant_pattern: r.get(2)?,
                    item_keyword: r.get(3)?,
                    target_category_code: r.get(4)?,
                    target_bucket: BucketType::parse(&r.get::<_, String>(5)?)
                        .map_err(|_| rusqlite::Error::InvalidQuery)?,
                    hit_count: r.get(6)?,
                    updated_at_epoch_ms: r.get(7)?,
                    sync_state: SyncState::parse(&r.get::<_, String>(8)?)
                        .map_err(|_| rusqlite::Error::InvalidQuery)?,
                })
            })?
            .collect::<Result<Vec<_>, _>>()?;
        Ok(rows)
    }

    pub fn upsert_merchant_rule(
        &mut self,
        workspace_id: &str,
        merchant_pattern: &str,
        item_keyword: &str,
        target_category_code: &str,
        target_bucket: BucketType,
        updated_at_epoch_ms: i64,
    ) -> CoreResult<MerchantCorrectionRule> {
        let mp = normalize_merchant_key(merchant_pattern);
        let ik = item_keyword.trim().to_ascii_lowercase();
        if mp.is_empty() && ik.is_empty() {
            return Err(CoreError::Validation(
                "Pola merchant atau kata kunci item wajib diisi".into(),
            ));
        }
        let ts = if updated_at_epoch_ms > 0 {
            updated_at_epoch_ms
        } else {
            Utc::now().timestamp_millis()
        };
        let existing_id: Option<String> = self
            .db
            .query_row(
                "SELECT id FROM merchant_correction_rules WHERE workspace_id=?1 AND merchant_pattern=?2 AND item_keyword=?3",
                params![workspace_id, mp, ik],
                |r| r.get(0),
            )
            .optional()?;
        let id = existing_id.unwrap_or_else(|| Uuid::new_v4().to_string());
        if self
            .db
            .query_row(
                "SELECT 1 FROM merchant_correction_rules WHERE id=?1",
                [&id],
                |r| r.get::<_, i64>(0),
            )
            .optional()?
            .is_some()
        {
            self.db.execute(
                "UPDATE merchant_correction_rules
                 SET target_category_code=?2, target_bucket=?3, hit_count=hit_count+1, updated_at_epoch_ms=?4, sync_state='pending'
                 WHERE id=?1",
                params![id, target_category_code, target_bucket.as_str(), ts],
            )?;
        } else {
            self.db.execute(
                "INSERT INTO merchant_correction_rules(id,workspace_id,merchant_pattern,item_keyword,target_category_code,target_bucket,hit_count,updated_at_epoch_ms,sync_state)
                 VALUES (?1,?2,?3,?4,?5,?6,1,?7,'pending')",
                params![id, workspace_id, mp, ik, target_category_code, target_bucket.as_str(), ts],
            )?;
        }
        self.db
            .query_row(
                "SELECT id,workspace_id,merchant_pattern,item_keyword,target_category_code,target_bucket,hit_count,updated_at_epoch_ms,sync_state
                 FROM merchant_correction_rules WHERE id=?1",
                [&id],
                |r| {
                    Ok(MerchantCorrectionRule {
                        id: r.get(0)?,
                        workspace_id: r.get(1)?,
                        merchant_pattern: r.get(2)?,
                        item_keyword: r.get(3)?,
                        target_category_code: r.get(4)?,
                        target_bucket: BucketType::parse(&r.get::<_, String>(5)?)
                            .map_err(|_| rusqlite::Error::InvalidQuery)?,
                        hit_count: r.get(6)?,
                        updated_at_epoch_ms: r.get(7)?,
                        sync_state: SyncState::parse(&r.get::<_, String>(8)?)
                            .map_err(|_| rusqlite::Error::InvalidQuery)?,
                    })
                },
            )
            .map_err(Into::into)
    }

    pub fn delete_merchant_rule(&mut self, workspace_id: &str, rule_id: &str) -> CoreResult<bool> {
        let deleted = self.db.execute(
            "DELETE FROM merchant_correction_rules WHERE workspace_id=?1 AND id=?2",
            params![workspace_id, rule_id],
        )?;
        Ok(deleted > 0)
    }

    pub fn enqueue_and_parse_receipt(
        &mut self,
        workspace_id: &str,
        evidence_id: Option<&str>,
        raw_ocr_text: &str,
        phash_hex: &str,
        source: ReceiptSource,
        fallback_date: &str,
    ) -> CoreResult<ReceiptQueueItem> {
        validate_date(fallback_date)?;
        let rules = self.list_merchant_rules(workspace_id)?;
        let now = Utc::now().timestamp_millis();
        let queue_id = Uuid::new_v4().to_string();
        let draft = parse_indonesian_receipt(raw_ocr_text, source, fallback_date, &rules);
        let extracted_json = serde_json::to_string(&draft)?;
        let status = if draft.grand_total_minor > 0 || !draft.merchant.is_empty() {
            ReceiptQueueStatus::ReadyForReview
        } else {
            ReceiptQueueStatus::Failed
        };
        let err_msg = if status == ReceiptQueueStatus::Failed {
            "Teks struk belum terbaca; silakan isi nominal secara manual".to_owned()
        } else {
            String::new()
        };
        self.db.execute(
            "INSERT INTO receipt_ingestion_queue(id,workspace_id,evidence_id,source,status,phash_hex,extracted_json,error_message,created_at_epoch_ms,updated_at_epoch_ms)
             VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?9)",
            params![
                queue_id,
                workspace_id,
                evidence_id,
                source.as_str(),
                status.as_str(),
                phash_hex.trim(),
                extracted_json,
                err_msg,
                now
            ],
        )?;
        self.get_receipt_queue_item(workspace_id, &queue_id)
    }

    pub fn enqueue_pending_receipt(
        &mut self,
        workspace_id: &str,
        evidence_id: Option<&str>,
        source: ReceiptSource,
        phash_hex: &str,
    ) -> CoreResult<ReceiptQueueItem> {
        let now = Utc::now().timestamp_millis();
        let queue_id = Uuid::new_v4().to_string();
        self.db.execute(
            "INSERT INTO receipt_ingestion_queue(id,workspace_id,evidence_id,source,status,phash_hex,extracted_json,error_message,created_at_epoch_ms,updated_at_epoch_ms)
             VALUES (?1,?2,?3,?4,'pending',?5,'','',?6,?6)",
            params![queue_id, workspace_id, evidence_id, source.as_str(), phash_hex.trim(), now],
        )?;
        self.get_receipt_queue_item(workspace_id, &queue_id)
    }

    pub fn update_queue_item_draft(
        &mut self,
        workspace_id: &str,
        queue_id: &str,
        mut draft: ExtractedReceiptDto,
    ) -> CoreResult<ReceiptQueueItem> {
        validate_receipt_math(&mut draft);
        let json = serde_json::to_string(&draft)?;
        let now = Utc::now().timestamp_millis();
        let changed = self.db.execute(
            "UPDATE receipt_ingestion_queue
             SET status='ready_for_review', extracted_json=?3, error_message='', updated_at_epoch_ms=?4
             WHERE workspace_id=?1 AND id=?2",
            params![workspace_id, queue_id, json, now],
        )?;
        if changed == 0 {
            return Err(CoreError::NotFound(
                "Item antrean struk tidak ditemukan".into(),
            ));
        }
        self.get_receipt_queue_item(workspace_id, queue_id)
    }

    pub fn delete_queue_item(&mut self, workspace_id: &str, queue_id: &str) -> CoreResult<bool> {
        let changed = self.db.execute(
            "DELETE FROM receipt_ingestion_queue WHERE workspace_id=?1 AND id=?2",
            params![workspace_id, queue_id],
        )?;
        Ok(changed > 0)
    }

    pub fn get_receipt_queue_item(
        &self,
        workspace_id: &str,
        queue_id: &str,
    ) -> CoreResult<ReceiptQueueItem> {
        self.db
            .query_row(
                "SELECT id,workspace_id,evidence_id,source,status,phash_hex,extracted_json,error_message,created_at_epoch_ms,updated_at_epoch_ms
                 FROM receipt_ingestion_queue WHERE workspace_id=?1 AND id=?2",
                params![workspace_id, queue_id],
                |r| {
                    let ext_str: String = r.get(6)?;
                    let extracted = if ext_str.trim().is_empty() {
                        None
                    } else {
                        serde_json::from_str::<ExtractedReceiptDto>(&ext_str).ok()
                    };
                    Ok(ReceiptQueueItem {
                        id: r.get(0)?,
                        workspace_id: r.get(1)?,
                        evidence_id: r.get(2)?,
                        source: ReceiptSource::parse(&r.get::<_, String>(3)?)
                            .map_err(|_| rusqlite::Error::InvalidQuery)?,
                        status: ReceiptQueueStatus::parse(&r.get::<_, String>(4)?)
                            .map_err(|_| rusqlite::Error::InvalidQuery)?,
                        phash_hex: r.get(5)?,
                        extracted,
                        error_message: r.get(7)?,
                        created_at_epoch_ms: r.get(8)?,
                        updated_at_epoch_ms: r.get(9)?,
                    })
                },
            )
            .optional()?
            .ok_or_else(|| CoreError::NotFound("Item antrean struk tidak ditemukan".into()))
    }

    pub fn list_receipt_queue(&self, workspace_id: &str) -> CoreResult<Vec<ReceiptQueueItem>> {
        let mut stmt = self.db.prepare(
            "SELECT id,workspace_id,evidence_id,source,status,phash_hex,extracted_json,error_message,created_at_epoch_ms,updated_at_epoch_ms
             FROM receipt_ingestion_queue
             WHERE workspace_id=?1 AND status != 'confirmed'
             ORDER BY created_at_epoch_ms DESC",
        )?;
        let rows = stmt
            .query_map([workspace_id], |r| {
                let ext_str: String = r.get(6)?;
                let extracted = if ext_str.trim().is_empty() {
                    None
                } else {
                    serde_json::from_str::<ExtractedReceiptDto>(&ext_str).ok()
                };
                Ok(ReceiptQueueItem {
                    id: r.get(0)?,
                    workspace_id: r.get(1)?,
                    evidence_id: r.get(2)?,
                    source: ReceiptSource::parse(&r.get::<_, String>(3)?)
                        .map_err(|_| rusqlite::Error::InvalidQuery)?,
                    status: ReceiptQueueStatus::parse(&r.get::<_, String>(4)?)
                        .map_err(|_| rusqlite::Error::InvalidQuery)?,
                    phash_hex: r.get(5)?,
                    extracted,
                    error_message: r.get(7)?,
                    created_at_epoch_ms: r.get(8)?,
                    updated_at_epoch_ms: r.get(9)?,
                })
            })?
            .collect::<Result<Vec<_>, _>>()?;
        Ok(rows)
    }

    pub fn list_receipts(
        &self,
        workspace_id: &str,
        start_date: Option<&str>,
        end_date: Option<&str>,
    ) -> CoreResult<Vec<ReceiptRecord>> {
        let sql = match (start_date, end_date) {
            (Some(_), Some(_)) => {
                "SELECT id,workspace_id,evidence_id,order_id,phash_hex,merchant,merchant_norm,service_type,tx_type,source,
                        occurred_date,occurred_time,occurred_epoch_ms,payment_method,route_summary,
                        subtotal_minor,tax_minor,service_fee_minor,delivery_fee_minor,platform_fee_minor,tip_minor,discount_minor,rounding_minor,
                        grand_total_minor,math_status,math_delta_minor,confidence_bps,raw_text_redacted,journal_id,created_at_epoch_ms,updated_at_epoch_ms,sync_state
                 FROM receipts WHERE workspace_id=?1 AND occurred_date BETWEEN ?2 AND ?3
                 ORDER BY occurred_date DESC, created_at_epoch_ms DESC"
            }
            _ => {
                "SELECT id,workspace_id,evidence_id,order_id,phash_hex,merchant,merchant_norm,service_type,tx_type,source,
                        occurred_date,occurred_time,occurred_epoch_ms,payment_method,route_summary,
                        subtotal_minor,tax_minor,service_fee_minor,delivery_fee_minor,platform_fee_minor,tip_minor,discount_minor,rounding_minor,
                        grand_total_minor,math_status,math_delta_minor,confidence_bps,raw_text_redacted,journal_id,created_at_epoch_ms,updated_at_epoch_ms,sync_state
                 FROM receipts WHERE workspace_id=?1
                 ORDER BY occurred_date DESC, created_at_epoch_ms DESC"
            }
        };
        let mut stmt = self.db.prepare(sql)?;
        let map_row = |r: &rusqlite::Row<'_>| {
            Ok(ReceiptRecord {
                id: r.get(0)?,
                workspace_id: r.get(1)?,
                evidence_id: r.get(2)?,
                order_id: r.get(3)?,
                phash_hex: r.get(4)?,
                merchant: r.get(5)?,
                merchant_norm: r.get(6)?,
                service_type: ReceiptServiceType::parse(&r.get::<_, String>(7)?)
                    .map_err(|_| rusqlite::Error::InvalidQuery)?,
                tx_type: ReceiptTxType::parse(&r.get::<_, String>(8)?)
                    .map_err(|_| rusqlite::Error::InvalidQuery)?,
                source: ReceiptSource::parse(&r.get::<_, String>(9)?)
                    .map_err(|_| rusqlite::Error::InvalidQuery)?,
                occurred_date: r.get(10)?,
                occurred_time: r.get(11)?,
                occurred_epoch_ms: r.get(12)?,
                payment_method: r.get(13)?,
                route_summary: r.get(14)?,
                fees: FeeBreakdown {
                    subtotal_minor: r.get(15)?,
                    tax_minor: r.get(16)?,
                    service_fee_minor: r.get(17)?,
                    delivery_fee_minor: r.get(18)?,
                    platform_fee_minor: r.get(19)?,
                    tip_minor: r.get(20)?,
                    discount_minor: r.get(21)?,
                    rounding_minor: r.get(22)?,
                },
                grand_total_minor: r.get(23)?,
                math_status: ReceiptMathStatus::parse(&r.get::<_, String>(24)?)
                    .map_err(|_| rusqlite::Error::InvalidQuery)?,
                math_delta_minor: r.get(25)?,
                confidence_bps: u32::try_from(r.get::<_, i64>(26)?).unwrap_or(0),
                raw_text_redacted: r.get(27)?,
                journal_id: r.get(28)?,
                created_at_epoch_ms: r.get(29)?,
                updated_at_epoch_ms: r.get(30)?,
                sync_state: SyncState::parse(&r.get::<_, String>(31)?)
                    .map_err(|_| rusqlite::Error::InvalidQuery)?,
            })
        };
        let rows = match (start_date, end_date) {
            (Some(s), Some(e)) => stmt
                .query_map(params![workspace_id, s, e], map_row)?
                .collect::<Result<Vec<_>, _>>()?,
            _ => stmt
                .query_map([workspace_id], map_row)?
                .collect::<Result<Vec<_>, _>>()?,
        };
        Ok(rows)
    }

    pub fn list_receipt_line_items(
        &self,
        workspace_id: &str,
        receipt_id: &str,
    ) -> CoreResult<Vec<ReceiptLineItemRecord>> {
        let mut stmt = self.db.prepare(
            "SELECT id,receipt_id,workspace_id,line_no,name,qty_milli,unit_price_minor,discount_minor,line_total_minor,bucket_type,account_code,child_journal_id
             FROM receipt_line_items WHERE workspace_id=?1 AND receipt_id=?2 ORDER BY line_no ASC",
        )?;
        let rows = stmt
            .query_map(params![workspace_id, receipt_id], |r| {
                Ok(ReceiptLineItemRecord {
                    id: r.get(0)?,
                    receipt_id: r.get(1)?,
                    workspace_id: r.get(2)?,
                    line_no: r.get(3)?,
                    name: r.get(4)?,
                    qty_milli: r.get(5)?,
                    unit_price_minor: r.get(6)?,
                    discount_minor: r.get(7)?,
                    line_total_minor: r.get(8)?,
                    bucket_type: BucketType::parse(&r.get::<_, String>(9)?)
                        .map_err(|_| rusqlite::Error::InvalidQuery)?,
                    account_code: r.get(10)?,
                    child_journal_id: r.get(11)?,
                })
            })?
            .collect::<Result<Vec<_>, _>>()?;
        Ok(rows)
    }

    #[allow(clippy::too_many_arguments)]
    pub fn check_receipt_duplicate(
        &self,
        workspace_id: &str,
        order_id: &str,
        phash_hex: &str,
        merchant: &str,
        grand_total_minor: i64,
        occurred_date: &str,
        occurred_time: Option<&str>,
    ) -> CoreResult<Option<DuplicateMatch>> {
        let epoch_ms = compute_occurred_epoch_ms(occurred_date, occurred_time);
        let existing = self.list_receipts(workspace_id, None, None)?;
        for rec in &existing {
            if let Some(reason) = is_duplicate_receipt(
                order_id,
                phash_hex,
                merchant,
                grand_total_minor,
                epoch_ms,
                rec,
            ) {
                return Ok(Some(DuplicateMatch {
                    receipt_id: rec.id.clone(),
                    match_reason: reason,
                    merchant: rec.merchant.clone(),
                    grand_total_minor: rec.grand_total_minor,
                    occurred_date: rec.occurred_date.clone(),
                }));
            }
        }
        Ok(None)
    }

    pub fn preview_receipt_impact(
        &self,
        workspace_id: &str,
        draft: &ExtractedReceiptDto,
        anchor_date: &str,
        split_mixed_basket: bool,
    ) -> CoreResult<ReceiptImpactPreview> {
        let analytics = self.get_personal_analytics(workspace_id, anchor_date)?;
        let excluded_as_transfer = draft.tx_type == ReceiptTxType::WalletTopup;
        let split_totals = build_split_totals(draft, split_mixed_basket);
        let added_living: i64 = if excluded_as_transfer {
            0
        } else {
            split_totals
                .iter()
                .filter(|s| s.bucket_type.is_consumption())
                .fold(0i64, |acc, s| acc.saturating_add(s.amount_minor))
        };
        let added_for_bucket: i64 = if excluded_as_transfer {
            0
        } else {
            split_totals
                .iter()
                .filter(|s| s.bucket_type == draft.default_bucket)
                .fold(0i64, |acc, s| acc.saturating_add(s.amount_minor))
        };

        let target_pacing = analytics
            .bucket_pacing
            .iter()
            .find(|b| b.bucket_type == draft.default_bucket);
        let before_util = target_pacing.and_then(|b| b.utilization_bps);
        let after_util = target_pacing.and_then(|b| {
            compute_bps(
                b.spent_minor.saturating_add(added_for_bucket),
                b.budget_minor,
            )
        });

        let before_safe = analytics.summary.daily_safe_to_spend_minor;
        let remaining_days = analytics.cycle.remaining_days.max(1);
        let remaining_living_after = analytics
            .summary
            .living_budget_minor
            .saturating_sub(
                analytics
                    .summary
                    .living_cost_minor
                    .saturating_add(added_living),
            )
            .max(0);
        let after_safe = if analytics.summary.living_budget_minor > 0 {
            remaining_living_after / remaining_days
        } else {
            0
        };

        let before_bri = analytics.summary.burn_rate_bps;
        let after_bri = if analytics.summary.living_budget_minor > 0
            && analytics.cycle.elapsed_days > 0
        {
            let spend_after = analytics
                .summary
                .living_cost_minor
                .saturating_add(added_living);
            let num = i128::from(spend_after) * i128::from(analytics.cycle.total_days) * 10_000i128;
            let den = i128::from(analytics.summary.living_budget_minor)
                * i128::from(analytics.cycle.elapsed_days);
            Some(i64::try_from(num / den).unwrap_or(i64::MAX))
        } else {
            None
        };
        let pushes_over_pace = !excluded_as_transfer
            && after_bri.is_some_and(|b| b > 10_500)
            && before_bri.is_none_or(|b| b <= 10_500);

        Ok(ReceiptImpactPreview {
            target_bucket: draft.default_bucket,
            before_utilization_bps: before_util,
            after_utilization_bps: after_util,
            before_safe_to_spend_minor: before_safe,
            after_safe_to_spend_minor: after_safe,
            before_bri_bps: before_bri,
            after_bri_bps: after_bri,
            pushes_over_pace,
            excluded_as_transfer,
            split_totals,
        })
    }

    #[allow(clippy::too_many_arguments)]
    pub fn confirm_receipt_expense(
        &mut self,
        workspace_id: &str,
        queue_id: Option<&str>,
        evidence_id: Option<&str>,
        phash_hex: &str,
        mut draft: ExtractedReceiptDto,
        payment_wallet_code: &str,
        split_mixed_basket: bool,
        learn_rule: bool,
        user_note: &str,
    ) -> CoreResult<ReceiptRecord> {
        let ws = self.get_workspace(workspace_id)?;
        if ws.mode != WorkspaceMode::Personal {
            return Err(CoreError::WorkspaceMismatch(
                "Konfirmasi struk pribadi hanya untuk workspace Pribadi".into(),
            ));
        }
        validate_date(&draft.occurred_date)?;
        if draft.grand_total_minor <= 0 {
            return Err(CoreError::Validation(
                "Total struk harus lebih dari nol".into(),
            ));
        }
        validate_receipt_math(&mut draft);
        let receipt_id = Uuid::new_v4().to_string();
        let now = Utc::now().timestamp_millis();
        let occurred_epoch_ms =
            compute_occurred_epoch_ms(&draft.occurred_date, draft.occurred_time.as_deref());
        let merchant_norm = normalize_merchant_key(&draft.merchant);
        let plan_payday = self
            .get_salary_plan(workspace_id)?
            .map(|p| p.payday_day)
            .unwrap_or(1);
        let anchor = parse_anchor_date(&draft.occurred_date)?;
        let cycle = resolve_payday_cycle(anchor, plan_payday);

        let split_totals = build_split_totals(&draft, split_mixed_basket);
        let tx = self
            .db
            .transaction_with_behavior(TransactionBehavior::Immediate)?;

        let mut bucket_journal_map: BTreeMap<(String, BucketType), String> = BTreeMap::new();

        let primary_journal_id: String = if draft.tx_type == ReceiptTxType::WalletTopup {
            // Strictly record as internal transfer -> never inflates living cost!
            let target_wallet = "1120";
            let source_wallet = if payment_wallet_code == target_wallet {
                "1100"
            } else {
                payment_wallet_code
            };
            let note = if user_note.trim().is_empty() {
                format!("Top-up {} (Transfer)", draft.merchant)
            } else {
                user_note.trim().to_owned()
            };
            insert_journal(
                &tx,
                workspace_id,
                &JournalDraft {
                    local_date: draft.occurred_date.clone(),
                    timezone: ws.timezone.clone(),
                    note,
                    source_event_id: format!("receipt/{receipt_id}/topup"),
                    evidence_id: evidence_id.map(str::to_owned),
                    lines: vec![
                        PostingLine::debit(target_wallet, draft.grand_total_minor),
                        PostingLine::credit(source_wallet, draft.grand_total_minor),
                    ],
                },
                JournalStatus::Posted,
                None,
            )?
        } else if draft.tx_type == ReceiptTxType::Refund {
            let note = if user_note.trim().is_empty() {
                format!("Refund {}", draft.merchant)
            } else {
                user_note.trim().to_owned()
            };
            insert_journal(
                &tx,
                workspace_id,
                &JournalDraft {
                    local_date: draft.occurred_date.clone(),
                    timezone: ws.timezone.clone(),
                    note,
                    source_event_id: format!("receipt/{receipt_id}/refund"),
                    evidence_id: evidence_id.map(str::to_owned),
                    lines: vec![
                        PostingLine::debit(payment_wallet_code, draft.grand_total_minor),
                        PostingLine::credit(&draft.default_category_code, draft.grand_total_minor),
                    ],
                },
                JournalStatus::Posted,
                None,
            )?
        } else {
            let mut first_jid: Option<String> = None;
            for (idx, part) in split_totals.iter().enumerate() {
                if part.amount_minor <= 0 {
                    continue;
                }
                let note = if !user_note.trim().is_empty() && split_totals.len() == 1 {
                    user_note.trim().to_owned()
                } else if split_totals.len() > 1 {
                    format!(
                        "{} · {} ({} item)",
                        draft.merchant,
                        part.bucket_type.default_label(),
                        part.item_count.max(1)
                    )
                } else {
                    draft.merchant.clone()
                };
                let jid = insert_journal(
                    &tx,
                    workspace_id,
                    &JournalDraft {
                        local_date: draft.occurred_date.clone(),
                        timezone: ws.timezone.clone(),
                        note,
                        source_event_id: format!("receipt/{receipt_id}/{idx}"),
                        evidence_id: evidence_id.map(str::to_owned),
                        lines: vec![
                            PostingLine::debit(&part.account_code, part.amount_minor),
                            PostingLine::credit(payment_wallet_code, part.amount_minor),
                        ],
                    },
                    JournalStatus::Posted,
                    None,
                )?;
                tx.execute(
                    "INSERT INTO journal_bucket_meta(journal_id,workspace_id,bucket_type,cycle_year_month,updated_at_epoch_ms,sync_state)
                     VALUES (?1,?2,?3,?4,?5,'pending')
                     ON CONFLICT(journal_id) DO UPDATE SET bucket_type=excluded.bucket_type, cycle_year_month=excluded.cycle_year_month, updated_at_epoch_ms=excluded.updated_at_epoch_ms",
                    params![
                        jid,
                        workspace_id,
                        part.bucket_type.as_str(),
                        cycle.cycle_label,
                        now
                    ],
                )?;
                bucket_journal_map
                    .insert((part.account_code.clone(), part.bucket_type), jid.clone());
                if first_jid.is_none() {
                    first_jid = Some(jid);
                }
            }
            first_jid.ok_or_else(|| {
                CoreError::Validation("Nominal split struk harus lebih dari nol".into())
            })?
        };

        tx.execute(
            "INSERT INTO receipts(
                id,workspace_id,evidence_id,order_id,phash_hex,merchant,merchant_norm,service_type,tx_type,source,
                occurred_date,occurred_time,occurred_epoch_ms,payment_method,route_summary,
                subtotal_minor,tax_minor,service_fee_minor,delivery_fee_minor,platform_fee_minor,tip_minor,discount_minor,rounding_minor,
                grand_total_minor,math_status,math_delta_minor,confidence_bps,raw_text_redacted,journal_id,created_at_epoch_ms,updated_at_epoch_ms,sync_state
             ) VALUES (
                ?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,
                ?11,?12,?13,?14,?15,
                ?16,?17,?18,?19,?20,?21,?22,?23,
                ?24,?25,?26,?27,?28,?29,?30,?30,'pending'
             )",
            params![
                receipt_id,
                workspace_id,
                evidence_id,
                draft.order_id,
                phash_hex.trim(),
                draft.merchant,
                merchant_norm,
                draft.service_type.as_str(),
                draft.tx_type.as_str(),
                draft.source.as_str(),
                draft.occurred_date,
                draft.occurred_time,
                occurred_epoch_ms,
                draft.payment_method,
                draft.route_summary,
                draft.fees.subtotal_minor,
                draft.fees.tax_minor,
                draft.fees.service_fee_minor,
                draft.fees.delivery_fee_minor,
                draft.fees.platform_fee_minor,
                draft.fees.tip_minor,
                draft.fees.discount_minor,
                draft.fees.rounding_minor,
                draft.grand_total_minor,
                draft.math_status.as_str(),
                draft.math_delta_minor,
                i64::from(draft.confidence.overall_bps),
                draft.raw_text_redacted,
                primary_journal_id,
                now
            ],
        )?;

        for (idx, item) in draft.line_items.iter().enumerate() {
            let child_jid = bucket_journal_map
                .get(&(item.account_code.clone(), item.bucket_type))
                .cloned()
                .unwrap_or_else(|| primary_journal_id.clone());
            tx.execute(
                "INSERT INTO receipt_line_items(id,receipt_id,workspace_id,line_no,name,qty_milli,unit_price_minor,discount_minor,line_total_minor,bucket_type,account_code,child_journal_id)
                 VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11,?12)",
                params![
                    Uuid::new_v4().to_string(),
                    receipt_id,
                    workspace_id,
                    i64::try_from(idx).unwrap_or(0),
                    item.name,
                    item.qty_milli,
                    item.unit_price_minor,
                    item.discount_minor,
                    item.line_total_minor,
                    item.bucket_type.as_str(),
                    item.account_code,
                    child_jid
                ],
            )?;
        }

        if let Some(qid) = queue_id {
            tx.execute(
                "UPDATE receipt_ingestion_queue SET status='confirmed', updated_at_epoch_ms=?3 WHERE workspace_id=?1 AND id=?2",
                params![workspace_id, qid, now],
            )?;
        }

        record_audit(
            &tx,
            workspace_id,
            "receipt.confirm",
            &format!(
                "{receipt_id} | {} | {}",
                draft.merchant, draft.grand_total_minor
            ),
        )?;
        tx.commit()?;

        if learn_rule && draft.tx_type == ReceiptTxType::Expense && !merchant_norm.is_empty() {
            self.upsert_merchant_rule(
                workspace_id,
                &merchant_norm,
                "",
                &draft.default_category_code,
                draft.default_bucket,
                now,
            )?;
        }

        self.list_receipts(workspace_id, None, None)?
            .into_iter()
            .find(|r| r.id == receipt_id)
            .ok_or_else(|| CoreError::Storage("Gagal memuat ulang struk tersimpan".into()))
    }

    pub fn compute_and_save_ai_insights(
        &mut self,
        workspace_id: &str,
        anchor_date: &str,
    ) -> CoreResult<Vec<AiInsightCard>> {
        let analytics = self.get_personal_analytics(workspace_id, anchor_date)?;
        let receipts = self.list_receipts(
            workspace_id,
            Some(&analytics.cycle.start_date),
            Some(&analytics.cycle.end_date),
        )?;
        let mut delivery_fee_total_minor = 0i64;
        let mut delivery_order_count = 0u32;
        let mut ride_hailing_spend_minor = 0i64;
        let mut ride_hailing_count = 0u32;
        let mut public_transit_spend_minor = 0i64;
        let mut public_transit_count = 0u32;

        for r in &receipts {
            if r.tx_type != ReceiptTxType::Expense {
                continue;
            }
            match r.service_type {
                ReceiptServiceType::FoodDelivery => {
                    let fees = r
                        .fees
                        .delivery_fee_minor
                        .saturating_add(r.fees.service_fee_minor)
                        .saturating_add(r.fees.platform_fee_minor);
                    delivery_fee_total_minor = delivery_fee_total_minor.saturating_add(fees);
                    delivery_order_count = delivery_order_count.saturating_add(1);
                }
                ReceiptServiceType::RideHailing => {
                    ride_hailing_spend_minor =
                        ride_hailing_spend_minor.saturating_add(r.grand_total_minor);
                    ride_hailing_count = ride_hailing_count.saturating_add(1);
                }
                ReceiptServiceType::PublicTransit => {
                    public_transit_spend_minor =
                        public_transit_spend_minor.saturating_add(r.grand_total_minor);
                    public_transit_count = public_transit_count.saturating_add(1);
                }
                _ => {}
            }
        }

        let plan = self.get_salary_plan(workspace_id)?;
        let planned_needs = plan
            .as_ref()
            .and_then(|p| {
                p.buckets
                    .iter()
                    .find(|b| b.bucket_type == BucketType::Needs)
                    .map(|b| b.allocated_minor)
            })
            .unwrap_or(0);
        let facts = MonthlyFinancialFacts {
            cycle_label: analytics.cycle.cycle_label.clone(),
            net_income_minor: plan.as_ref().map(|p| p.total_income_minor).unwrap_or(0),
            living_cost_minor: analytics.summary.living_cost_minor,
            needs_spend_minor: analytics.summary.needs_spent_minor,
            wants_spend_minor: analytics.summary.wants_spent_minor,
            delivery_fee_total_minor,
            delivery_order_count,
            ride_hailing_spend_minor,
            ride_hailing_count,
            public_transit_spend_minor,
            public_transit_count,
            planned_ef_needs_baseline_minor: planned_needs,
            rolling_ef_needs_avg_minor: analytics.emergency_fund.baseline_needs_minor,
            ef_multiplier_months: analytics.emergency_fund.multiplier_months,
            burn_rate_index_bps: analytics.summary.burn_rate_bps,
            total_receipts_count: u32::try_from(receipts.len()).unwrap_or(0),
        };
        let cards = build_grounded_ai_insights(&facts);
        let now = Utc::now().timestamp_millis();
        self.db.execute(
            "DELETE FROM ai_insight_snapshots WHERE workspace_id=?1 AND cycle_label=?2",
            params![workspace_id, analytics.cycle.cycle_label],
        )?;
        for c in &cards {
            self.db.execute(
                "INSERT INTO ai_insight_snapshots(id,workspace_id,cycle_label,kind,severity,title,summary,primary_metric_label,primary_metric_minor,facts_json,created_at_epoch_ms)
                 VALUES (?1,?2,?3,?4,?5,?6,?7,?8,?9,?10,?11)",
                params![
                    c.id,
                    workspace_id,
                    c.cycle_label,
                    c.kind.as_str(),
                    c.severity.as_str(),
                    c.title,
                    c.summary,
                    c.primary_metric_label,
                    c.primary_metric_minor,
                    c.facts_json,
                    now
                ],
            )?;
        }
        Ok(cards)
    }

    pub fn list_ai_insights(
        &self,
        workspace_id: &str,
        cycle_label: &str,
    ) -> CoreResult<Vec<AiInsightCard>> {
        let mut stmt = self.db.prepare(
            "SELECT id,cycle_label,kind,severity,title,summary,primary_metric_label,primary_metric_minor,facts_json
             FROM ai_insight_snapshots WHERE workspace_id=?1 AND cycle_label=?2",
        )?;
        let rows = stmt
            .query_map(params![workspace_id, cycle_label], |r| {
                Ok(AiInsightCard {
                    id: r.get(0)?,
                    cycle_label: r.get(1)?,
                    kind: AiInsightKind::parse(&r.get::<_, String>(2)?)
                        .map_err(|_| rusqlite::Error::InvalidQuery)?,
                    severity: AiInsightSeverity::parse(&r.get::<_, String>(3)?)
                        .map_err(|_| rusqlite::Error::InvalidQuery)?,
                    title: r.get(4)?,
                    summary: r.get(5)?,
                    primary_metric_label: r.get(6)?,
                    primary_metric_minor: r.get(7)?,
                    facts_json: r.get(8)?,
                })
            })?
            .collect::<Result<Vec<_>, _>>()?;
        Ok(rows)
    }

    pub fn enforce_receipt_image_retention(
        &mut self,
        workspace_id: &str,
        max_age_days: i64,
        now_epoch_ms: i64,
    ) -> CoreResult<u32> {
        let cutoff = now_epoch_ms.saturating_sub(max_age_days.max(1) * 86_400 * 1000);
        let mut stmt = self.db.prepare(
            "SELECT r.id, r.evidence_id, e.encrypted_path
             FROM receipts r
             JOIN evidence e ON e.id = r.evidence_id
             WHERE r.workspace_id=?1 AND r.created_at_epoch_ms < ?2",
        )?;
        let stale: Vec<(String, String, String)> = stmt
            .query_map(params![workspace_id, cutoff], |r| {
                Ok((r.get(0)?, r.get(1)?, r.get(2)?))
            })?
            .collect::<Result<Vec<_>, _>>()?;
        drop(stmt);

        let mut purged = 0u32;
        for (receipt_id, evidence_id, rel_path) in stale {
            let full = self.data_dir.join(&rel_path);
            if full.exists() {
                let _ = std::fs::remove_file(&full);
            }
            self.db.execute(
                "UPDATE receipts SET evidence_id=NULL WHERE workspace_id=?1 AND id=?2",
                params![workspace_id, receipt_id],
            )?;
            let _ = self.db.execute(
                "UPDATE journal SET evidence_id=NULL WHERE workspace_id=?1 AND evidence_id=?2",
                params![workspace_id, evidence_id],
            );
            purged = purged.saturating_add(1);
        }
        Ok(purged)
    }
}

fn build_split_totals(
    draft: &ExtractedReceiptDto,
    split_mixed_basket: bool,
) -> Vec<BucketSplitTotal> {
    if !split_mixed_basket || draft.line_items.is_empty() {
        return vec![BucketSplitTotal {
            bucket_type: draft.default_bucket,
            account_code: draft.default_category_code.clone(),
            amount_minor: draft.grand_total_minor,
            item_count: draft.line_items.len().max(1),
        }];
    }
    // Group line items by (bucket_type, account_code) and reconcile fees/tax/discount/rounding proportionally
    // onto the largest group so sum(split_totals) == draft.grand_total_minor down to the last rupiah!
    let mut grouped: BTreeMap<(BucketType, String), (i64, usize)> = BTreeMap::new();
    for item in &draft.line_items {
        if item.line_total_minor <= 0 {
            continue;
        }
        let entry = grouped
            .entry((item.bucket_type, item.account_code.clone()))
            .or_insert((0, 0));
        entry.0 = entry.0.saturating_add(item.line_total_minor);
        entry.1 = entry.1.saturating_add(1);
    }
    if grouped.is_empty() {
        return vec![BucketSplitTotal {
            bucket_type: draft.default_bucket,
            account_code: draft.default_category_code.clone(),
            amount_minor: draft.grand_total_minor,
            item_count: 1,
        }];
    }
    let mut parts: Vec<BucketSplitTotal> = grouped
        .into_iter()
        .map(
            |((bucket_type, account_code), (amount_minor, item_count))| BucketSplitTotal {
                bucket_type,
                account_code,
                amount_minor,
                item_count,
            },
        )
        .collect();
    let sum_items: i64 = parts
        .iter()
        .fold(0i64, |acc, p| acc.saturating_add(p.amount_minor));
    let diff = draft.grand_total_minor.saturating_sub(sum_items);
    if diff != 0 {
        // Attach fee/discount/rounding remainder to the largest bucket (clamping at >= 0)
        if let Some(largest) = parts.iter_mut().max_by_key(|p| p.amount_minor) {
            largest.amount_minor = largest.amount_minor.saturating_add(diff).max(0);
        }
        // Final check: if clamping caused drift, adjust total on first non-zero item
        let check_sum: i64 = parts
            .iter()
            .fold(0i64, |acc, p| acc.saturating_add(p.amount_minor));
        let residual = draft.grand_total_minor.saturating_sub(check_sum);
        if residual != 0
            && let Some(first) = parts.first_mut()
        {
            first.amount_minor = first.amount_minor.saturating_add(residual).max(0);
        }
    }
    parts.retain(|p| p.amount_minor > 0);
    parts
}
