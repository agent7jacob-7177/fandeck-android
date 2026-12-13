// Flattens PNG screenshots onto an opaque RGB canvas (App Store Connect rejects images with an alpha
// channel). Lossless: draws each image into an 8-bit RGB bitmap without alpha and writes a PNG.
// usage: swift scripts/flatten-png.swift <in.png> <out.png> [<in.png> <out.png> ...]
import CoreGraphics
import Foundation
import ImageIO
import UniformTypeIdentifiers

func fail(_ message: String) -> Never {
    FileHandle.standardError.write(Data("flatten-png: \(message)\n".utf8))
    exit(1)
}

let args = Array(CommandLine.arguments.dropFirst())
if args.isEmpty || args.count % 2 != 0 { fail("usage: flatten-png.swift <in.png> <out.png> [...]") }

for pair in stride(from: 0, to: args.count, by: 2) {
    let input = URL(fileURLWithPath: args[pair])
    let output = URL(fileURLWithPath: args[pair + 1])
    guard let source = CGImageSourceCreateWithURL(input as CFURL, nil),
          let image = CGImageSourceCreateImageAtIndex(source, 0, nil)
    else { fail("cannot read \(input.path)") }
    let space = CGColorSpace(name: CGColorSpace.sRGB)!
    guard let context = CGContext(
        data: nil, width: image.width, height: image.height, bitsPerComponent: 8, bytesPerRow: 0,
        space: image.colorSpace ?? space, bitmapInfo: CGImageAlphaInfo.noneSkipLast.rawValue
    ) else { fail("no bitmap context for \(input.path)") }
    let rect = CGRect(x: 0, y: 0, width: image.width, height: image.height)
    context.setFillColor(CGColor(red: 1, green: 1, blue: 1, alpha: 1))
    context.fill(rect)
    context.draw(image, in: rect)
    guard let flat = context.makeImage(),
          let dest = CGImageDestinationCreateWithURL(output as CFURL, UTType.png.identifier as CFString, 1, nil)
    else { fail("cannot write \(output.path)") }
    CGImageDestinationAddImage(dest, flat, nil)
    if !CGImageDestinationFinalize(dest) { fail("cannot write \(output.path)") }
    print("\(output.lastPathComponent) \(image.width)x\(image.height) RGB")
}
