import SwiftUI
import UIKit

/// Colours shared by the sentence display, the PDF pages and the text view.
enum Theme {
    private static func rgb(_ hex: UInt32, alpha: CGFloat = 1) -> UIColor {
        UIColor(red: CGFloat((hex >> 16) & 0xFF) / 255, green: CGFloat((hex >> 8) & 0xFF) / 255,
                blue: CGFloat(hex & 0xFF) / 255, alpha: alpha)
    }

    /// Light sepia, like old paper. Used for the sentence display and (multiplied in) for PDF pages.
    static let paper = rgb(0xF2E8CF)
    /// Slightly darker sepia for the app chrome around the paper.
    static let chrome = rgb(0xE3D6B4)
    /// Ocean blue text.
    static let ink = rgb(0x0B5D8F)
    /// Muted text for hints and empty states.
    static let muted = rgb(0x6F6648)
    /// Body text colour in the plain-text document view.
    static let body = rgb(0x2B2417)
    /// Sky blue used for the sentence highlight (translucent when painted over the document).
    static let sky = rgb(0x38ACF0)
    static let skyFill = rgb(0x38ACF0, alpha: 0.38)
}
