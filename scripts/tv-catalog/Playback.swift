import AVFoundation
import CoreText
import Foundation
import UniformTypeIdentifiers

private let width = 640
private let height = 360
private let framesPerSecond: Int32 = 12
private let duration = 300
private let segmentSeconds: Int32 = 4

private struct PlaybackError: Error, CustomStringConvertible {
    let description: String

    init(_ description: String) {
        self.description = description
    }
}

private func drawText(_ text: String, x: CGFloat, y: CGFloat, size: CGFloat, in context: CGContext) {
    let attributes = [
        kCTFontAttributeName: CTFontCreateWithName("Menlo-Bold" as CFString, size, nil),
        kCTForegroundColorAttributeName: CGColor(gray: 1, alpha: 1)
    ] as CFDictionary
    let attributed = CFAttributedStringCreate(nil, text as CFString, attributes)!
    context.textPosition = CGPoint(x: x, y: y)
    CTLineDraw(CTLineCreateWithAttributedString(attributed), context)
}

private func drawFrame(_ frame: Int, in buffer: CVPixelBuffer) throws {
    CVPixelBufferLockBaseAddress(buffer, [])
    defer { CVPixelBufferUnlockBaseAddress(buffer, []) }
    guard let context = CGContext(
        data: CVPixelBufferGetBaseAddress(buffer),
        width: width,
        height: height,
        bitsPerComponent: 8,
        bytesPerRow: CVPixelBufferGetBytesPerRow(buffer),
        space: CGColorSpaceCreateDeviceRGB(),
        bitmapInfo: CGBitmapInfo.byteOrder32Little.rawValue | CGImageAlphaInfo.noneSkipFirst.rawValue
    ) else {
        throw PlaybackError("Could not draw the test pattern")
    }

    context.setFillColor(red: 0.06, green: 0.09, blue: 0.15, alpha: 1)
    context.fill(CGRect(x: 0, y: 0, width: width, height: height))
    let colors: [(CGFloat, CGFloat, CGFloat)] = [
        (0.90, 0.31, 0.33), (0.96, 0.67, 0.23), (0.90, 0.83, 0.32), (0.32, 0.71, 0.52),
        (0.36, 0.73, 0.82), (0.35, 0.49, 0.91), (0.67, 0.40, 0.81), (0.91, 0.92, 0.94)
    ]
    for (index, color) in colors.enumerated() {
        context.setFillColor(red: color.0, green: color.1, blue: color.2, alpha: 1)
        context.fill(CGRect(x: 32 + index * 72, y: 130, width: 68, height: 126))
    }

    let second = frame / Int(framesPerSecond)
    let timecode = String(format: "%02d:%02d.%02d", second / 60, second % 60, frame % Int(framesPerSecond))
    drawText("POPCORN  /  MIRE DE TEST", x: 32, y: 305, size: 23, in: context)
    drawText(timecode, x: 32, y: 73, size: 30, in: context)

    let scan = frame * 6 % 552
    context.setFillColor(CGColor(gray: 0.04, alpha: 1))
    context.fill(CGRect(x: 32 + scan, y: 130, width: 14, height: 126))
    context.setFillColor(CGColor(gray: 1, alpha: 1))
    context.fill(CGRect(x: 37 + scan, y: 130, width: 4, height: 126))

    context.setFillColor(red: 0.24, green: 0.31, blue: 0.43, alpha: 1)
    context.fill(CGRect(x: 32, y: 40, width: 576, height: 6))
    context.setFillColor(red: 0.36, green: 0.73, blue: 0.82, alpha: 1)
    context.fill(CGRect(x: 32, y: 40, width: 576 * (frame + 1) / (duration * Int(framesPerSecond)), height: 6))
}

private func waitForInput(_ input: AVAssetWriterInput, writer: AVAssetWriter) throws {
    while !input.isReadyForMoreMediaData {
        guard writer.status == .writing else {
            throw writer.error ?? PlaybackError("Video writing stopped")
        }
        Thread.sleep(forTimeInterval: 0.002)
    }
}

private func finish(_ writer: AVAssetWriter, input: AVAssetWriterInput) throws {
    let finished = DispatchSemaphore(value: 0)
    input.markAsFinished()
    writer.finishWriting { finished.signal() }
    finished.wait()
    guard writer.status == .completed else {
        throw writer.error ?? PlaybackError("Video writing failed")
    }
}

private func writeVideo(at output: URL) throws {
    let writer = try AVAssetWriter(outputURL: output, fileType: .mp4)
    writer.shouldOptimizeForNetworkUse = true
    let input = AVAssetWriterInput(mediaType: .video, outputSettings: [
        AVVideoCodecKey: AVVideoCodecType.h264,
        AVVideoWidthKey: width,
        AVVideoHeightKey: height,
        AVVideoCompressionPropertiesKey: [
            AVVideoProfileLevelKey: AVVideoProfileLevelH264BaselineAutoLevel,
            AVVideoAverageBitRateKey: 450_000,
            AVVideoMaxKeyFrameIntervalKey: Int(framesPerSecond * segmentSeconds),
            AVVideoExpectedSourceFrameRateKey: Int(framesPerSecond),
            AVVideoAllowFrameReorderingKey: false
        ]
    ])
    let adaptor = AVAssetWriterInputPixelBufferAdaptor(assetWriterInput: input, sourcePixelBufferAttributes: [
        kCVPixelBufferPixelFormatTypeKey as String: kCVPixelFormatType_32BGRA,
        kCVPixelBufferWidthKey as String: width,
        kCVPixelBufferHeightKey as String: height
    ])
    writer.add(input)
    guard writer.startWriting() else {
        throw writer.error ?? PlaybackError("Could not start H.264 encoding")
    }
    writer.startSession(atSourceTime: .zero)
    guard let pool = adaptor.pixelBufferPool else {
        throw PlaybackError("Video pixel buffer pool is unavailable")
    }
    for frame in 0..<(duration * Int(framesPerSecond)) {
        try waitForInput(input, writer: writer)
        var buffer: CVPixelBuffer?
        guard CVPixelBufferPoolCreatePixelBuffer(nil, pool, &buffer) == kCVReturnSuccess, let buffer else {
            throw PlaybackError("Video pixel buffer allocation failed")
        }
        try drawFrame(frame, in: buffer)
        let time = CMTime(value: Int64(frame), timescale: framesPerSecond)
        guard adaptor.append(buffer, withPresentationTime: time) else {
            throw writer.error ?? PlaybackError("Could not append video frame")
        }
    }
    writer.endSession(atSourceTime: CMTime(seconds: Double(duration), preferredTimescale: framesPerSecond))
    try finish(writer, input: input)
}

private class HLSSegments: NSObject, AVAssetWriterDelegate {
    let directory: URL
    private var durations: [Double] = []
    private var error: Error?

    init(directory: URL) {
        self.directory = directory
    }

    func assetWriter(
        _ writer: AVAssetWriter,
        didOutputSegmentData segmentData: Data,
        segmentType: AVAssetSegmentType,
        segmentReport: AVAssetSegmentReport?
    ) {
        guard error == nil else { return }
        do {
            switch segmentType {
            case .initialization:
                try segmentData.write(to: directory.appendingPathComponent("init.mp4"))
            case .separable:
                guard let duration = segmentReport?.trackReports.first?.duration.seconds,
                      duration.isFinite, duration > 0 else {
                    throw PlaybackError("Invalid HLS segment duration")
                }
                let name = "segment-\(durations.count).m4s"
                try segmentData.write(to: directory.appendingPathComponent(name))
                durations.append(duration)
            @unknown default:
                throw PlaybackError("Unknown HLS segment type")
            }
        } catch {
            self.error = error
        }
    }

    func writePlaylist() throws {
        if let error { throw error }
        guard let longest = durations.max(), abs(durations.reduce(0, +) - Double(duration)) < 0.5 else {
            throw PlaybackError("HLS segments do not cover the full test pattern")
        }
        var lines = [
            "#EXTM3U",
            "#EXT-X-VERSION:7",
            "#EXT-X-TARGETDURATION:\(Int(ceil(longest)))",
            "#EXT-X-MEDIA-SEQUENCE:0",
            "#EXT-X-PLAYLIST-TYPE:VOD",
            "#EXT-X-INDEPENDENT-SEGMENTS",
            "#EXT-X-MAP:URI=\"/demo/init.mp4\""
        ]
        for (index, length) in durations.enumerated() {
            lines.append(String(format: "#EXTINF:%.3f,", locale: Locale(identifier: "en_US_POSIX"), length))
            lines.append("/demo/segment-\(index).m4s")
        }
        lines.append("#EXT-X-ENDLIST")
        try (lines.joined(separator: "\n") + "\n").write(
            to: directory.appendingPathComponent("playlist.m3u8"), atomically: true, encoding: .utf8
        )
    }
}

private func writeHLS(from video: URL, to directory: URL) async throws {
    let asset = AVURLAsset(url: video)
    guard let track = try await asset.loadTracks(withMediaType: .video).first,
          let format = try await track.load(.formatDescriptions).first else {
        throw PlaybackError("The test pattern has no video track")
    }
    let reader = try AVAssetReader(asset: asset)
    let output = AVAssetReaderTrackOutput(track: track, outputSettings: nil)
    output.alwaysCopiesSampleData = false
    reader.add(output)

    let writer = AVAssetWriter(contentType: .mpeg4Movie)
    let delegate = HLSSegments(directory: directory)
    writer.delegate = delegate
    writer.outputFileTypeProfile = .mpeg4AppleHLS
    writer.preferredOutputSegmentInterval = CMTime(value: Int64(segmentSeconds), timescale: 1)
    writer.initialSegmentStartTime = .zero
    let input = AVAssetWriterInput(mediaType: .video, outputSettings: nil, sourceFormatHint: format)
    writer.add(input)
    guard reader.startReading() else {
        throw reader.error ?? PlaybackError("Could not read the test pattern")
    }
    guard writer.startWriting() else {
        throw writer.error ?? PlaybackError("Could not start HLS packaging")
    }
    writer.startSession(atSourceTime: .zero)
    while let sample = output.copyNextSampleBuffer() {
        try waitForInput(input, writer: writer)
        guard input.append(sample) else {
            throw writer.error ?? PlaybackError("Could not package HLS video sample")
        }
    }
    guard reader.status == .completed else {
        throw reader.error ?? PlaybackError("Reading the test pattern failed")
    }
    try finish(writer, input: input)
    try delegate.writePlaylist()
}

do {
    guard CommandLine.arguments.count == 2 else {
        throw PlaybackError("Expected the test pattern output directory")
    }
    let directory = URL(fileURLWithPath: CommandLine.arguments[1], isDirectory: true)
    let pending = directory.appendingPathComponent("video.pending.mp4")
    let video = directory.appendingPathComponent("video.mp4")
    try writeVideo(at: pending)
    try FileManager.default.moveItem(at: pending, to: video)
    try await writeHLS(from: video, to: directory)
} catch {
    FileHandle.standardError.write(Data("\(error)\n".utf8))
    exit(1)
}
