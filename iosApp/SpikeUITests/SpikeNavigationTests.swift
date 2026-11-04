import XCTest

/// Phase 0 spike: Navigation3 on iOS. Push a second key, pop it with the left-edge swipe, then push and pop with the button.
final class SpikeNavigationTests: XCTestCase {
    func testPushAndEdgeSwipeBack() {
        let app = XCUIApplication()
        app.launch()

        let push = app.buttons["Push SpikeDetail"]
        XCTAssertTrue(push.waitForExistence(timeout: 20), "home screen")
        attach(app, "1-home")
        push.tap()
        let detail = app.staticTexts["Swipe from the left edge or tap back to pop."]
        XCTAssertTrue(detail.waitForExistence(timeout: 5), "pushed")
        attach(app, "2-detail")

        // iOS back gesture: drag from the very left edge towards the middle.
        let edge = app.coordinate(withNormalizedOffset: CGVector(dx: 0.0, dy: 0.5))
        edge.press(forDuration: 0.05, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.85, dy: 0.5)))
        XCTAssertTrue(push.waitForExistence(timeout: 5), "edge swipe popped back to home")
        XCTAssertFalse(detail.exists)
        attach(app, "3-after-swipe")

        push.tap()
        XCTAssertTrue(detail.waitForExistence(timeout: 5))
        app.buttons["Back"].tap()
        XCTAssertTrue(push.waitForExistence(timeout: 5), "back button popped")

        // haze: scroll the coloured rows under the glass bar.
        app.swipeUp()
        app.swipeUp()
        attach(app, "4-haze-scrolled")
    }

    private func attach(_ app: XCUIApplication, _ name: String) {
        let shot = XCTAttachment(screenshot: app.screenshot())
        shot.name = name
        shot.lifetime = .keepAlways
        add(shot)
    }
}
