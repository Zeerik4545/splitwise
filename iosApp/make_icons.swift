// Draws the iOS app icon and launch mark from brand mark A2 (app/src/main/res/drawable/brand_mark.xml, itself
// design-assets/incoming/brand_mark/mark_A2_colour.svg) into iosApp/iosApp/Assets.xcassets.
// Run from iosApp/: `swift make_icons.swift`
import CoreGraphics
import Foundation
import ImageIO
import UniformTypeIdentifiers

let assets = URL(fileURLWithPath: "iosApp/Assets.xcassets")

func rgb(_ hex: UInt32) -> CGColor {
    CGColor(srgbRed: CGFloat(hex >> 16 & 0xFF) / 255, green: CGFloat(hex >> 8 & 0xFF) / 255, blue: CGFloat(hex & 0xFF) / 255, alpha: 1)
}

/// A [px]-square PNG with the 48-unit mark scaled into a [box]-px square at the centre, on [ground] (nil: transparent).
func render(_ px: Int, box: CGFloat, ground: CGColor?, to url: URL) {
    let ctx = CGContext(data: nil, width: px, height: px, bitsPerComponent: 8, bytesPerRow: 0,
                        space: CGColorSpace(name: CGColorSpace.sRGB)!,
                        bitmapInfo: (ground == nil ? CGImageAlphaInfo.premultipliedLast : .noneSkipLast).rawValue)!
    if let ground { ctx.setFillColor(ground); ctx.fill(CGRect(x: 0, y: 0, width: px, height: px)) }
    // SVG coordinates: y down, 48 units into the box.
    ctx.translateBy(x: 0, y: CGFloat(px)); ctx.scaleBy(x: 1, y: -1)
    ctx.translateBy(x: (CGFloat(px) - box) / 2, y: (CGFloat(px) - box) / 2)
    ctx.scaleBy(x: box / 48, y: box / 48)
    ctx.setLineCap(.round); ctx.setLineJoin(.round)
    func lines(_ color: UInt32, _ segments: [[CGPoint]]) {
        ctx.setStrokeColor(rgb(color)); ctx.setLineWidth(6)
        for segment in segments { ctx.beginPath(); ctx.addLines(between: segment); ctx.strokePath() }
    }
    lines(0x1F5FBF, [[.init(x: 10, y: 38), .init(x: 14, y: 38), .init(x: 18.34, y: 29.66)],
                     [.init(x: 29.66, y: 18.34), .init(x: 34, y: 14), .init(x: 38, y: 14)]])
    lines(0xC8480F, [[.init(x: 10, y: 10), .init(x: 14, y: 10), .init(x: 18.34, y: 18.34)],
                     [.init(x: 29.66, y: 29.66), .init(x: 34, y: 34), .init(x: 38, y: 34)]])
    ctx.setStrokeColor(rgb(0xFFFFFF)); ctx.setLineWidth(4)
    ctx.strokeEllipse(in: CGRect(x: 18, y: 18, width: 12, height: 12))
    let dest = CGImageDestinationCreateWithURL(url as CFURL, UTType.png.identifier as CFString, 1, nil)!
    CGImageDestinationAddImage(dest, ctx.makeImage()!, nil)
    CGImageDestinationFinalize(dest)
}

func write(_ json: String, to dir: URL) {
    try! FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
    try! json.write(to: dir.appendingPathComponent("Contents.json"), atomically: true, encoding: .utf8)
}

let ink = rgb(0x101820) // app/src/main/res/values/colors.xml
write(#"{ "info" : { "author" : "xcode", "version" : 1 } }"#, to: assets)

// Launcher: Android's adaptive foreground is the mark inset 19.5% of 108dp, and 72dp of it shows: the 48-unit box is 91.5%.
let icon = assets.appendingPathComponent("AppIcon.appiconset")
write(#"{ "images" : [ { "filename" : "AppIcon.png", "idiom" : "universal", "platform" : "ios", "size" : "1024x1024" } ], "info" : { "author" : "xcode", "version" : 1 } }"#, to: icon)
render(1024, box: 937, ground: ink, to: icon.appendingPathComponent("AppIcon.png"))

// Launch screen: Android's splash icon (splash_mark.xml) is the mark inset 22% of 288dp, a 160dp box, on ink.
let mark = assets.appendingPathComponent("LaunchMark.imageset")
write(#"{ "images" : [ { "filename" : "LaunchMark@2x.png", "idiom" : "universal", "scale" : "2x" }, { "filename" : "LaunchMark@3x.png", "idiom" : "universal", "scale" : "3x" } ], "info" : { "author" : "xcode", "version" : 1 } }"#, to: mark)
render(320, box: 320, ground: nil, to: mark.appendingPathComponent("LaunchMark@2x.png"))
render(480, box: 480, ground: nil, to: mark.appendingPathComponent("LaunchMark@3x.png"))

write(#"{ "colors" : [ { "color" : { "color-space" : "srgb", "components" : { "alpha" : "1.000", "red" : "0x10", "green" : "0x18", "blue" : "0x20" } }, "idiom" : "universal" } ], "info" : { "author" : "xcode", "version" : 1 } }"#,
      to: assets.appendingPathComponent("LaunchBackground.colorset"))
