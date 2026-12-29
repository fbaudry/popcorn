import CoreGraphics
import CoreText
import Foundation
import ImageIO

struct Request: Decodable {
    let kind: String
    let itemID: Int
    let title: String
    let genre: String
}

struct Random {
    var state: UInt64

    mutating func next() -> CGFloat {
        state &+= 0x9E3779B97F4A7C15
        var value = state
        value = (value ^ (value >> 30)) &* 0xBF58476D1CE4E5B9
        value = (value ^ (value >> 27)) &* 0x94D049BB133111EB
        value ^= value >> 31
        return CGFloat(value >> 11) / 9_007_199_254_740_992
    }

    mutating func inRange(_ lower: CGFloat, _ upper: CGFloat) -> CGFloat {
        lower + next() * (upper - lower)
    }
}

let space = CGColorSpace(name: CGColorSpace.sRGB)!
let ink: UInt32 = 0x080D1C
let paper: UInt32 = 0xFFF9E9

func color(_ hex: UInt32, _ opacity: CGFloat = 1) -> CGColor {
    CGColor(
        red: CGFloat((hex >> 16) & 255) / 255,
        green: CGFloat((hex >> 8) & 255) / 255,
        blue: CGFloat(hex & 255) / 255,
        alpha: opacity
    )
}

struct Palette {
    let night: UInt32
    let sky: UInt32
    let glow: UInt32
    let accent: UInt32

    init(_ night: UInt32, _ sky: UInt32, _ glow: UInt32, _ accent: UInt32) {
        self.night = night
        self.sky = sky
        self.glow = glow
        self.accent = accent
    }
}

let palettes = [
    Palette(0x151736, 0x3D4389, 0xF79674, 0xFFD49D),
    Palette(0x081D29, 0x156872, 0x57CBC3, 0xD5F9AE),
    Palette(0x260C29, 0x883860, 0xF46B70, 0xFFBD81),
    Palette(0x241513, 0x8B4625, 0xF79946, 0xFFE2A0),
    Palette(0x1B1233, 0x5E388F, 0xB377F8, 0xE9D1F8),
    Palette(0x132625, 0x3C6242, 0x9CBF58, 0xF1DBA3),
    Palette(0x0B1730, 0x1E5996, 0x51BDFA, 0xC4F1F4),
    Palette(0x29121B, 0x822D37, 0xCA6A38, 0xFFF0AC),
    Palette(0x1D2236, 0x525E74, 0xF0AC89, 0xFFEAD5),
    Palette(0x21182B, 0x6C405D, 0xFF8A65, 0xFFE6BD),
]

enum Motif: CaseIterable {
    case mountains, eclipse, skyline, waves, arches, dunes

    static func select(for genre: String, sample: CGFloat) -> Motif {
        let options: [Motif]
        switch genre.folding(options: [.diacriticInsensitive, .caseInsensitive], locale: nil) {
        case let name where name.contains("sport") || name.contains("action"):
            options = [.skyline, .waves, .arches]
        case let name where name.contains("fiction") || name.contains("fantast"):
            options = [.eclipse, .eclipse, .mountains, .arches]
        case let name where name.contains("nature") || name.contains("document") || name.contains("aventure"):
            options = [.mountains, .mountains, .dunes, .waves]
        case let name where name.contains("polic") || name.contains("thriller"):
            options = [.skyline, .skyline, .eclipse, .mountains]
        default:
            options = allCases
        }
        return options[Int(sample * CGFloat(options.count))]
    }
}

struct Canvas {
    let cg: CGContext
    let bounds: CGRect
    let palette: Palette

    var w: CGFloat { bounds.width }
    var h: CGFloat { bounds.height }
    var unit: CGFloat { min(w, h) }

    func rect(_ x: CGFloat, _ y: CGFloat, _ width: CGFloat, _ height: CGFloat, _ fill: CGColor) {
        cg.setFillColor(fill)
        cg.fill(CGRect(x: x, y: y, width: width, height: height))
    }

    func circle(_ x: CGFloat, _ y: CGFloat, _ radius: CGFloat, _ fill: CGColor) {
        cg.setFillColor(fill)
        cg.fillEllipse(in: CGRect(x: x - radius, y: y - radius,
                                  width: radius * 2, height: radius * 2))
    }

    func outline(_ x: CGFloat, _ y: CGFloat, _ radius: CGFloat, _ stroke: CGColor, _ width: CGFloat) {
        cg.setStrokeColor(stroke)
        cg.setLineWidth(width)
        cg.strokeEllipse(in: CGRect(x: x - radius, y: y - radius,
                                    width: radius * 2, height: radius * 2))
    }

    func gradient(_ stops: [CGColor], at locations: [CGFloat], from start: CGPoint, to end: CGPoint) {
        let gradient = CGGradient(colorsSpace: space, colors: stops as CFArray, locations: locations)!
        cg.drawLinearGradient(gradient, start: start, end: end,
                              options: [.drawsBeforeStartLocation, .drawsAfterEndLocation])
    }

    func halo(_ x: CGFloat, _ y: CGFloat, _ radius: CGFloat) {
        let gradient = CGGradient(colorsSpace: space,
                                  colors: [color(palette.glow, 0.53), color(palette.sky, 0)] as CFArray,
                                  locations: [0, 1])!
        let center = CGPoint(x: x, y: y)
        cg.drawRadialGradient(gradient, startCenter: center, startRadius: 0,
                              endCenter: center, endRadius: radius, options: [])
    }

    func path(_ points: [CGPoint], fill: CGColor? = nil, stroke: CGColor? = nil, width: CGFloat = 1) {
        cg.beginPath()
        cg.addLines(between: points)
        if let fill {
            cg.closePath()
            cg.setFillColor(fill)
            cg.fillPath()
        } else if let stroke {
            cg.setLineWidth(width)
            cg.setStrokeColor(stroke)
            cg.strokePath()
        }
    }

    func sky(center: CGPoint, random: inout Random) {
        gradient([color(palette.night), color(palette.sky), color(palette.glow), color(palette.night)],
                 at: [0, 0.42, 0.70, 1], from: .zero, to: CGPoint(x: w * 0.18, y: h))
        halo(center.x, center.y, unit * 0.57)
        for _ in 0..<72 {
            let x = random.inRange(0, w)
            let y = random.inRange(0, h * 0.64)
            circle(x, y, random.inRange(0.25, 1.15), color(paper, random.inRange(0.13, 0.62)))
        }
    }

    func mountains(center: CGPoint, random: inout Random) {
        circle(center.x, center.y, unit * 0.15, color(palette.accent))
        let base = max(h * 0.52, center.y + unit * 0.15)
        let layerColors = [color(palette.glow), color(palette.sky), color(palette.night), color(ink)]
        for (index, fill) in layerColors.enumerated() {
            let depth = CGFloat(index)
            let ridgeY = base + depth * unit * 0.10
            let step = w / CGFloat(9 + index * 3)
            var ridge: [CGPoint] = []
            for summit in 0...(10 + index * 3) {
                let x = step * CGFloat(summit) - step * 0.4
                let y = ridgeY - random.inRange(unit * 0.02, unit * 0.23) * (summit.isMultiple(of: 2) ? 1 : 0.45)
                ridge.append(CGPoint(x: x, y: y))
            }
            path(ridge + [CGPoint(x: w * 1.1, y: h), CGPoint(x: -step, y: h)], fill: fill)
            path(ridge, stroke: color(palette.accent, 0.48 - depth * 0.08), width: 0.8)
        }
    }

    func eclipse(center: CGPoint, random: inout Random) {
        let radius = unit * random.inRange(0.14, 0.22)
        cg.saveGState()
        cg.translateBy(x: center.x, y: center.y)
        cg.rotate(by: -random.inRange(0.22, 0.57))
        for ring in 0..<10 {
            let d = radius * (2.35 + CGFloat(ring) * 0.20)
            cg.setLineWidth(ring == 4 ? 1.7 : 0.65)
            cg.setStrokeColor(color(palette.accent, ring == 4 ? 0.84 : 0.30))
            cg.strokeEllipse(in: CGRect(x: -d * 0.65, y: -d * 0.24, width: d * 1.3, height: d * 0.48))
        }
        cg.restoreGState()
        for ring in 1...8 {
            outline(center.x, center.y, radius + CGFloat(ring) * 1.35,
                    color(palette.accent, 0.40 / CGFloat(ring)), 1.7)
        }
        circle(center.x, center.y, radius, color(palette.accent))
        circle(center.x + radius * 0.1, center.y - radius * 0.07, radius * 0.96, color(palette.night))
        circle(center.x + radius * 1.65, center.y - radius * 0.83, radius * 0.10, color(palette.accent))
    }

    func skyline(center: CGPoint, random: inout Random) {
        circle(center.x, center.y, unit * 0.18, color(palette.accent))
        let base = h * 0.72
        for depth in 0..<2 {
            var x: CGFloat = -6
            while x < w {
                let width = random.inRange(unit * 0.035, unit * 0.13)
                let y = base - random.inRange(unit * 0.04, unit * 0.31) + CGFloat(depth) * unit * 0.08
                let fill = color(depth == 0 ? palette.sky : palette.night)
                rect(x, y, width, h - y, fill)
                if width > unit * 0.08 {
                    rect(x + width * 0.45, y - unit * 0.04, 1.3, unit * 0.04, fill)
                }
                let spacing = max(6, unit * 0.023)
                for windowX in stride(from: x + spacing * 0.5, to: x + width - 3, by: spacing) {
                    for windowY in stride(from: y + spacing * 0.9, to: base, by: spacing) {
                        if random.next() < 0.40 {
                            rect(windowX, windowY, spacing * 0.28, spacing * 0.23,
                                 color(palette.accent, random.inRange(0.36, 0.86)))
                        }
                    }
                }
                x += width + random.inRange(2, 6)
            }
        }
        rect(0, base + unit * 0.05, w, 1, color(palette.glow, 0.56))
    }

    func waves(center: CGPoint, random: inout Random) {
        circle(center.x, center.y, unit * 0.17, color(palette.accent))
        let phase = random.inRange(0, .pi * 2)
        for line in 0..<29 {
            let depth = CGFloat(line)
            let y = center.y + unit * (0.13 + depth * 0.021)
            let points = stride(from: CGFloat(0), through: w + 6, by: 6).map { x in
                let angle = x / unit * 5 + phase + depth * 0.23
                return CGPoint(x: x, y: y + sin(angle) * unit * (0.024 + depth * 0.0014)
                                          + cos(angle * 2.2) * unit * 0.009)
            }
            path(points, stroke: color(line.isMultiple(of: 5) ? palette.accent : palette.night,
                                       line.isMultiple(of: 5) ? 0.79 : 0.63),
                 width: line.isMultiple(of: 5) ? 1.5 : 1)
        }
    }

    func arches(center: CGPoint, random: inout Random) {
        let r = unit * random.inRange(0.09, 0.13)
        for line in (0..<11).reversed() {
            let index = CGFloat(line)
            let radius = r + index * unit * 0.028
            let axis = center.x - index * unit * 0.019
            let spring = center.y + index * unit * 0.027
            cg.beginPath()
            cg.move(to: CGPoint(x: axis - radius, y: h))
            cg.addLine(to: CGPoint(x: axis - radius, y: spring))
            cg.addArc(center: CGPoint(x: axis, y: spring), radius: radius,
                      startAngle: .pi, endAngle: 2 * .pi, clockwise: false)
            cg.addLine(to: CGPoint(x: axis + radius, y: h))
            cg.closePath()
            let fills = [palette.sky, palette.night, palette.glow, palette.night]
            cg.setFillColor(color(fills[line % fills.count]))
            cg.setStrokeColor(color(palette.accent, 0.55))
            cg.setLineWidth(line.isMultiple(of: 3) ? 2 : 0.9)
            cg.drawPath(using: .fillStroke)
        }
        circle(center.x, center.y + r * 0.15, r * 0.48, color(palette.accent))
    }

    func dunes(center: CGPoint, random: inout Random) {
        circle(center.x, center.y, unit * 0.18, color(palette.accent))
        let phase = random.inRange(0, 2 * .pi)
        let colors = [palette.glow, palette.sky, palette.night, ink]
        for (line, fill) in colors.enumerated() {
            let index = CGFloat(line)
            let y = center.y + unit * (0.14 + index * 0.15)
            let ridge = stride(from: CGFloat(0), through: w + 4, by: 4).map { x in
                let angle = x / unit * (1.7 + index * 0.43) + phase - index * 1.8
                return CGPoint(x: x, y: y + sin(angle) * unit * (0.12 + index * 0.009))
            }
            path(ridge + [CGPoint(x: w + 4, y: h), CGPoint(x: 0, y: h)], fill: color(fill))
            for contour in 0..<6 {
                let offset = CGFloat(contour) * unit * 0.009
                let traced = ridge.map { CGPoint(x: $0.x, y: $0.y + offset) }
                path(traced, stroke: color(palette.accent, contour == 0 ? 0.66 : 0.22), width: 0.8)
            }
        }
    }

    func texture(random: inout Random) {
        for _ in 0..<1700 {
            let x = random.inRange(0, w)
            let y = random.inRange(0, h)
            let value = random.next()
            rect(x, y, 0.75, 0.75, value < 0.52 ? color(paper, 0.18) : color(ink, 0.22))
        }
        let edge = unit * 0.030
        let box = bounds.insetBy(dx: edge, dy: edge)
        cg.setStrokeColor(color(paper, 0.24))
        cg.setLineWidth(0.75)
        cg.stroke(box)
    }
}

func textLine(_ text: String, font: CTFont, fill: CGColor) -> CTLine {
    CTLineCreateWithAttributedString(NSAttributedString(string: text, attributes: [
        NSAttributedString.Key(kCTFontAttributeName as String): font,
        NSAttributedString.Key(kCTForegroundColorAttributeName as String): fill,
    ]))
}

extension Canvas {
    func draw(_ line: CTLine, x: CGFloat, baseline: CGFloat) {
        cg.saveGState()
        cg.translateBy(x: x, y: baseline)
        cg.scaleBy(x: 1, y: -1)
        cg.textMatrix = .identity
        cg.textPosition = .zero
        CTLineDraw(line, cg)
        cg.restoreGState()
    }

    func labels(for request: Request) {
        let isLogo = request.kind == "logo"
        let margin = w * (isLogo ? 0.105 : 0.085)
        let shadeStart = h * (isLogo ? 0.39 : 0.29)
        gradient([color(ink, 0), color(ink, 0.96), color(ink)],
                 at: [0, isLogo ? 0.76 : 0.60, 1], from: CGPoint(x: 0, y: shadeStart), to: CGPoint(x: 0, y: h))

        let title = request.title.split(whereSeparator: \.isWhitespace).map(String.init)
        let safeTitle = title.isEmpty ? ["Popcorn"] : title
        let available = w - margin * 2
        let fontName = isLogo ? "AvenirNext-Heavy" : "AvenirNext-DemiBold"
        let maxLines = isLogo ? 2 : 3
        var size = isLogo ? 37 : 49
        let minSize = isLogo ? 23 : 26
        var lines: [String] = []
        var font: CTFont
        repeat {
            font = CTFontCreateWithName(fontName as CFString, CGFloat(size), nil)
            lines = [""]
            for word in safeTitle {
                let current = lines.removeLast()
                let next = current.isEmpty ? word : current + " " + word
                if current.isEmpty || CTLineGetTypographicBounds(textLine(next, font: font, fill: color(paper)),
                                                                nil, nil, nil) <= available {
                    lines.append(next)
                } else {
                    lines.append(current)
                    lines.append(word)
                }
            }
            if lines.count <= maxLines && lines.allSatisfy({
                CTLineGetTypographicBounds(textLine($0, font: font, fill: color(paper)), nil, nil, nil) <= available
            }) {
                break
            }
            size -= 2
        } while size >= minSize

        let lineHeight = CTFontGetSize(font) * 1.02
        // Popcorn crops the top and bottom, then overlays a language badge on series.
        let lastBaseline = isLogo ? h - margin - CTFontGetSize(font) * 0.2 : h * 0.705
        let visible = Array(lines.prefix(maxLines))
        let firstBaseline = lastBaseline - CGFloat(visible.count - 1) * lineHeight
        for (index, line) in visible.enumerated() {
            let more = index == visible.count - 1 && lines.count > visible.count
            let label = textLine(line + (more ? "…" : ""), font: font, fill: color(paper))
            let ellipsis = textLine("…", font: font, fill: color(paper))
            let fitted = CTLineCreateTruncatedLine(label, available, .end, ellipsis) ?? label
            draw(fitted, x: margin, baseline: firstBaseline + CGFloat(index) * lineHeight)
        }

        let tagY = firstBaseline - CTFontGetSize(font) * 0.98
        let tagFont = CTFontCreateWithName("AvenirNext-Bold" as CFString, isLogo ? 12 : 14, nil)
        let tag = request.genre.uppercased(with: Locale(identifier: "fr_FR"))
        let tagLine = textLine(tag, font: tagFont, fill: color(palette.accent))
        let tagEllipsis = textLine("…", font: tagFont, fill: color(palette.accent))
        draw(CTLineCreateTruncatedLine(tagLine, available, .end, tagEllipsis) ?? tagLine,
             x: margin, baseline: tagY)
        rect(margin, tagY - (isLogo ? 22 : 25), unit * 0.12, isLogo ? 2 : 3, color(palette.accent))
    }
}

func jpeg(for request: Request) -> Data? {
    let width: Int
    let height: Int
    switch request.kind {
    case "logo": (width, height) = (256, 256)
    case "poster": (width, height) = (360, 540)
    case "wide": (width, height) = (640, 360)
    default: return nil
    }
    guard let cg = CGContext(data: nil, width: width, height: height, bitsPerComponent: 8,
                             bytesPerRow: 0, space: space,
                             bitmapInfo: CGImageAlphaInfo.noneSkipLast.rawValue) else { return nil }

    var random = Random(state: UInt64(bitPattern: Int64(request.itemID)))
    let motif = Motif.select(for: request.genre, sample: random.next())
    let palette = palettes[Int(random.next() * CGFloat(palettes.count))]
    let canvas = Canvas(cg: cg, bounds: CGRect(x: 0, y: 0, width: width, height: height), palette: palette)
    cg.translateBy(x: 0, y: CGFloat(height))
    cg.scaleBy(x: 1, y: -1)

    let wide = request.kind == "wide"
    let center = CGPoint(x: canvas.w * random.inRange(wide ? 0.37 : 0.39, wide ? 0.75 : 0.65),
                         y: canvas.h * random.inRange(wide ? 0.31 : 0.24, wide ? 0.48 : 0.38))
    canvas.sky(center: center, random: &random)
    switch motif {
    case .mountains: canvas.mountains(center: center, random: &random)
    case .eclipse: canvas.eclipse(center: center, random: &random)
    case .skyline: canvas.skyline(center: center, random: &random)
    case .waves: canvas.waves(center: center, random: &random)
    case .arches: canvas.arches(center: center, random: &random)
    case .dunes: canvas.dunes(center: center, random: &random)
    }
    canvas.texture(random: &random)
    if !wide {
        canvas.labels(for: request)
    }

    let data = NSMutableData()
    guard let image = cg.makeImage(),
          let destination = CGImageDestinationCreateWithData(data, "public.jpeg" as CFString, 1, nil) else {
        return nil
    }
    CGImageDestinationAddImage(destination, image, [kCGImageDestinationLossyCompressionQuality: 0.83] as CFDictionary)
    return CGImageDestinationFinalize(destination) ? (data as Data) : nil
}

let decoder = JSONDecoder()
let output = FileHandle.standardOutput
while let line = readLine() {
    autoreleasepool {
        let request = try? decoder.decode(Request.self, from: Data(line.utf8))
        let image = request.flatMap(jpeg(for:)) ?? Data()
        var size = UInt32(image.count).bigEndian
        output.write(Data(bytes: &size, count: MemoryLayout<UInt32>.size))
        output.write(image)
    }
}
