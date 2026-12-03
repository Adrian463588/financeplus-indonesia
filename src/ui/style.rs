use super::Message;
use iced::{
    Background, Border, Color, Element, Font, Length, Theme, font,
    theme::Palette,
    widget::{Button, Column, Text, button, column, container, text, text_input},
};

pub const PRIMARY: Color = iced::color!(0x124D2E);
pub const BACKGROUND: Color = iced::color!(0xF6F8F5);
pub const SURFACE: Color = Color::WHITE;
pub const INK: Color = iced::color!(0x161C18);
pub const MUTED: Color = iced::color!(0x42564A);
pub const BORDER: Color = iced::color!(0xD4DFD6);
pub const MINT: Color = iced::color!(0xDDFCE6);
pub const LAVENDER: Color = iced::color!(0xECE6FA);
pub const OCEAN: Color = iced::color!(0xDFEDFE);
pub const SAND: Color = iced::color!(0xF6EBD5);
pub const ERROR: Color = iced::color!(0xA51D2D);
const DARK_SURFACE: Color = iced::color!(0x1D2620);
const DARK_BACKGROUND: Color = iced::color!(0x121914);

pub fn theme(dark: bool) -> Theme {
    Theme::custom(
        if dark { "Emerald Gelap" } else { "Emerald" },
        Palette {
            background: if dark { DARK_BACKGROUND } else { BACKGROUND },
            text: if dark { iced::color!(0xE2EBE4) } else { INK },
            primary: if dark {
                iced::color!(0xA9DAB6)
            } else {
                PRIMARY
            },
            success: if dark {
                iced::color!(0xA9DAB6)
            } else {
                PRIMARY
            },
            warning: if dark {
                iced::color!(0xFFD18A)
            } else {
                iced::color!(0x805000)
            },
            danger: if dark { iced::color!(0xFFB4AB) } else { ERROR },
        },
    )
}

pub fn strong<'a>(label: impl Into<String>, size: u32) -> Text<'a> {
    text(label.into()).size(size).font(Font {
        weight: font::Weight::Semibold,
        ..Font::with_name("Segoe UI")
    })
}

pub fn muted<'a>(label: impl Into<String>) -> Text<'a> {
    text(label.into())
        .size(13)
        .style(|theme: &Theme| text::Style {
            color: Some(if dark(theme) {
                iced::color!(0xBAC9BE)
            } else {
                MUTED
            }),
        })
}

pub fn info<'a>(label: impl Into<String>, bad: bool) -> Element<'a, Message> {
    container(text(label.into()).size(14))
        .padding([12, 16])
        .width(Length::Fill)
        .style(move |theme: &Theme| container::Style {
            text_color: Some(if bad {
                theme.palette().danger
            } else {
                theme.palette().text
            }),
            background: Some(
                if dark(theme) {
                    DARK_SURFACE
                } else if bad {
                    iced::color!(0xFBE7E7)
                } else {
                    MINT
                }
                .into(),
            ),
            border: Border::default().rounded(8),
            ..Default::default()
        })
        .into()
}

pub fn action<'a>(label: impl Into<String>, message: Message) -> Button<'a, Message> {
    button(text(label.into()).size(14))
        .on_press(message)
        .height(44)
        .padding([8, 14])
        .style(|theme, status| button::Style {
            border: Border::default().rounded(8),
            ..button::primary(theme, status)
        })
}

pub fn secondary<'a>(label: impl Into<String>, message: Message) -> Button<'a, Message> {
    button(text(label.into()).size(14))
        .on_press(message)
        .height(44)
        .padding([8, 14])
        .style(|theme, status| {
            let mut style = button::secondary(theme, status);
            style.border = Border::default().rounded(8);
            style
        })
}

pub fn nav<'a>(label: &'static str, message: Message, selected: bool) -> Button<'a, Message> {
    button(if selected {
        strong(label, 14)
    } else {
        text(label).size(14)
    })
    .on_press(message)
    .width(Length::Fill)
    .height(44)
    .padding([8, 12])
    .style(move |theme: &Theme, status| {
        let hot = status == button::Status::Hovered || status == button::Status::Pressed;
        let tinted = if dark(theme) {
            iced::color!(0x244C33)
        } else {
            MINT
        };
        button::Style {
            background: (selected || hot).then_some(Background::Color(tinted)),
            text_color: if selected {
                theme.palette().primary
            } else {
                theme.palette().text
            },
            border: Border::default().rounded(8),
            ..Default::default()
        }
    })
}

pub fn field<'a>(
    name: &'static str,
    placeholder: &'static str,
    value: &str,
    input: impl Fn(String) -> Message + 'a,
) -> Column<'a, Message> {
    column![
        muted(name),
        text_input(placeholder, value)
            .on_input(input)
            .size(14)
            .padding([12, 12])
            .style(|theme: &Theme, status| {
                let mut style = text_input::default(theme, status);
                style.border.radius = 8.into();
                if matches!(status, text_input::Status::Focused { .. }) {
                    style.border.width = 2.0;
                }
                style
            })
    ]
    .spacing(4)
}

pub fn panel<'a>(body: impl Into<Element<'a, Message>>) -> iced::widget::Container<'a, Message> {
    container(body)
        .width(Length::Fill)
        .padding(20)
        .style(|theme: &Theme| container::Style {
            background: Some(if dark(theme) { DARK_SURFACE } else { SURFACE }.into()),
            border: Border::default()
                .rounded(16)
                .width(1)
                .color(if dark(theme) {
                    iced::color!(0x405346)
                } else {
                    BORDER
                }),
            ..Default::default()
        })
}

pub fn tone<'a>(
    body: impl Into<Element<'a, Message>>,
    color: Color,
) -> iced::widget::Container<'a, Message> {
    container(body)
        .width(Length::Fill)
        .padding(16)
        .style(move |theme: &Theme| container::Style {
            background: Some(if dark(theme) { DARK_SURFACE } else { color }.into()),
            border: Border::default().rounded(16),
            ..Default::default()
        })
}

pub fn side(theme: &Theme) -> container::Style {
    container::Style {
        background: Some(if dark(theme) { DARK_SURFACE } else { SURFACE }.into()),
        ..Default::default()
    }
}

fn dark(theme: &Theme) -> bool {
    theme.palette().background == DARK_BACKGROUND
}
