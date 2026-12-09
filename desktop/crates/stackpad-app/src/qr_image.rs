//! The pairing QR code as a picture for the window.

use slint::{Image, Rgba8Pixel, SharedPixelBuffer};
use stackpad_link::qr::QrMatrix;

const MODULE_PIXELS: usize = 6;
const BORDER_MODULES: usize = 3;

pub fn image(matrix: &QrMatrix) -> Image {
    let side = (matrix.size() + BORDER_MODULES * 2) * MODULE_PIXELS;
    let mut buffer = SharedPixelBuffer::<Rgba8Pixel>::new(side as u32, side as u32);
    let pixels = buffer.make_mut_slice();
    for y in 0..side {
        for x in 0..side {
            let (mx, my) = (x / MODULE_PIXELS, y / MODULE_PIXELS);
            let dark = mx >= BORDER_MODULES
                && my >= BORDER_MODULES
                && matrix.is_dark(mx - BORDER_MODULES, my - BORDER_MODULES);
            let shade = if dark { 0 } else { 255 };
            pixels[y * side + x] = Rgba8Pixel::new(shade, shade, shade, 255);
        }
    }
    Image::from_rgba8(buffer)
}
