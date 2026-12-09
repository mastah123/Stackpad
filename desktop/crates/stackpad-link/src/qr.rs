//! Drawing the pairing QR code: the modules as a grid (for the app window) and as SVG.

use qrcode::{Color, QrCode};

use crate::error::{LinkError, Result};

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct QrMatrix {
    size: usize,
    dark: Vec<bool>,
}

impl QrMatrix {
    /// Modules per side, without the quiet border.
    pub fn size(&self) -> usize {
        self.size
    }

    pub fn is_dark(&self, x: usize, y: usize) -> bool {
        x < self.size && y < self.size && self.dark[y * self.size + x]
    }

    /// An SVG with a quiet border of `border` modules, black on white.
    pub fn to_svg(&self, border: usize) -> String {
        let total = self.size + border * 2;
        let mut path = String::new();
        for y in 0..self.size {
            for x in 0..self.size {
                if self.is_dark(x, y) {
                    path.push_str(&format!("M{},{}h1v1h-1z", x + border, y + border));
                }
            }
        }
        format!(
            "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 {total} {total}\" shape-rendering=\"crispEdges\">\
             <rect width=\"{total}\" height=\"{total}\" fill=\"#fff\"/><path d=\"{path}\" fill=\"#000\"/></svg>"
        )
    }
}

/// The QR code for `text`.
pub fn render(text: &str) -> Result<QrMatrix> {
    let code = QrCode::new(text.as_bytes()).map_err(|e| LinkError::Protocol(e.to_string()))?;
    Ok(QrMatrix {
        size: code.width(),
        dark: code
            .to_colors()
            .into_iter()
            .map(|c| c == Color::Dark)
            .collect(),
    })
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::payload::PairingPayload;

    #[test]
    fn a_pairing_code_fits_in_a_qr_code() {
        let payload = PairingPayload::new(
            "d".repeat(32),
            "My very long computer name".into(),
            vec!["192.168.100.200".into(), "10.0.0.7".into()],
            48500,
            "ab".repeat(32),
            "cd".repeat(16),
            1_800_000_000_000,
        );
        let matrix = render(&payload.to_qr_text()).unwrap();
        assert!(matrix.size() >= 21);
        // Every QR code has the same dark finder square in the top-left corner.
        assert!(matrix.is_dark(0, 0) && matrix.is_dark(6, 0) && matrix.is_dark(0, 6));
        assert!(!matrix.is_dark(matrix.size(), 0));
    }

    #[test]
    fn svg_has_the_border_and_one_square_per_dark_module() {
        let matrix = render("hello").unwrap();
        let svg = matrix.to_svg(4);
        let total = matrix.size() + 8;
        assert!(svg.starts_with("<svg"));
        assert!(svg.contains(&format!("viewBox=\"0 0 {total} {total}\"")));
        let dark = (0..matrix.size())
            .flat_map(|y| (0..matrix.size()).map(move |x| (x, y)))
            .filter(|&(x, y)| matrix.is_dark(x, y))
            .count();
        assert_eq!(svg.matches("h1v1h-1z").count(), dark);
    }
}
