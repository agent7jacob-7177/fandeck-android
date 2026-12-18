import XCTest

/// Throwaway evidence test (task 925): taps a Fan Deck notification banner or, with the mode
/// "open" / "unpin", the long-press action of it. The mode, and the signals, are files in
/// /tmp/fd-925-tools (the push is sent from outside with `xcrun simctl push`).
final class BannerTapUITests: XCTestCase {
    let dir = "/tmp/fd-925-tools"

    func write(_ name: String, _ text: String) {
        try? text.write(toFile: "\(dir)/\(name)", atomically: true, encoding: .utf8)
    }

    func testBanner() throws {
        let mode = (try? String(contentsOfFile: "\(dir)/mode", encoding: .utf8))?
            .trimmingCharacters(in: .whitespacesAndNewlines) ?? "tap"
        let springboard = XCUIApplication(bundleIdentifier: "com.apple.springboard")
        write("ready", "ready \(mode)")
        for _ in 0..<240 where !FileManager.default.fileExists(atPath: "\(dir)/pushed") { usleep(500_000) }
        if mode.hasPrefix("nc") { usleep(7_000_000) } else { usleep(2_400_000) }
        if mode.hasPrefix("nc") {
            let title = mode == "nc-open" ? "Open card" : "Unpin"
            springboard.coordinate(withNormalizedOffset: CGVector(dx: 0.15, dy: 0.0))
                .press(forDuration: 0.1, thenDragTo: springboard.coordinate(withNormalizedOffset: CGVector(dx: 0.15, dy: 0.8)))
            sleep(2)
            try? XCUIScreen.main.screenshot().pngRepresentation.write(to: URL(fileURLWithPath: "\(dir)/shots/nc-list.png"))
            springboard.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.79)).press(forDuration: 1.3)
            sleep(5)
            try? XCUIScreen.main.screenshot().pngRepresentation.write(to: URL(fileURLWithPath: "\(dir)/shots/nc-long-press.png"))
            write("action-shown", springboard.debugDescription)
            let button = springboard.descendants(matching: .any).matching(NSPredicate(format: "label == %@", title)).firstMatch
            XCTAssertTrue(button.waitForExistence(timeout: 5), "no \(title) action")
            button.tap()
        } else {  // the banner slides in about 2 s after the push, and stays a few seconds
        let spot = springboard.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.09))
        switch mode {
        case "tap":
            spot.tap()
        case "open", "unpin":
            let title = mode == "open" ? "Open card" : "Unpin"
            try? XCUIScreen.main.screenshot().pngRepresentation.write(to: URL(fileURLWithPath: "\(dir)/shots/pre-press.png"))
            let button = springboard.descendants(matching: .any).matching(NSPredicate(format: "label == %@", title)).firstMatch
            spot.press(forDuration: 0.9)
            usleep(1_000_000)
            try? XCUIScreen.main.screenshot().pngRepresentation.write(to: URL(fileURLWithPath: "\(dir)/shots/long-press.png"))
            write("action-shown-1", springboard.debugDescription)
            if !button.exists {
                // The banner may still be there: drag it down, which expands it as well.
                spot.press(forDuration: 0.1, thenDragTo: springboard.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.3)))
                usleep(1_000_000)
            }
            try? XCUIScreen.main.screenshot().pngRepresentation.write(to: URL(fileURLWithPath: "\(dir)/shots/after-drag.png"))
            write("action-shown", springboard.debugDescription)
            XCTAssertTrue(button.waitForExistence(timeout: 5), "no \(title) action")
            button.tap()
        default:
            XCTFail("mode")
        }
        }
        let app = XCUIApplication(bundleIdentifier: "com.code7.fandeck")
        sleep(4)
        write("app-state", "\(app.state.rawValue)")
        write("tree", app.debugDescription)
    }
}
