use financeplus::ledger::{Draft, Ledger, Line, Period};

#[test]
fn post_is_atomic_balanced_and_idempotent_then_reverse_in_open_period() {
    let mut ledger = Ledger::memory().unwrap();
    let entry = Draft {
        date: "2026-01-05".into(),
        note: "Saldo awal".into(),
        lines: vec![Line::debit("1100", 100_000), Line::credit("3100", 100_000)],
        document_id: None,
    };
    let mut invalid = entry.clone();
    invalid.lines[1].credit -= 1;
    assert!(ledger.post(&invalid, "opening").is_err());
    assert!(ledger.journals().unwrap().is_empty());
    let posted = ledger.post(&entry, "opening").unwrap();
    assert_eq!(ledger.post(&entry, "opening").unwrap(), posted);
    assert!(ledger.post(&invalid, "opening").is_err());
    assert_eq!(
        ledger
            .report(&Period::month(2026, 1).unwrap())
            .unwrap()
            .cash,
        100_000
    );
    ledger.close_through("2026-01-31").unwrap();
    assert!(ledger.post(&entry, "another").is_err());
    let reversal = ledger
        .reverse(posted, "2026-02-01", "Koreksi saldo")
        .unwrap();
    assert_ne!(reversal, posted);
    assert_eq!(ledger.journals().unwrap().len(), 2);
    assert_eq!(
        ledger
            .report(&Period::month(2026, 1).unwrap())
            .unwrap()
            .cash,
        100_000
    );
    assert_eq!(
        ledger
            .report(&Period::month(2026, 2).unwrap())
            .unwrap()
            .cash,
        0
    );
    assert!(ledger.reverse(posted, "2026-02-02", "Duplikat").is_err());
    ledger.verify_audit().unwrap();
}
