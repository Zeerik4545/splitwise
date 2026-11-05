import XCTest

/// The iOS screenshot tour, run by tools/screenshots_ios.sh once per variant (light, dark, largetext, rtl): signs out,
/// shoots the auth screens, signs in as demo@test.dev and shoots the main screens to $SCREENSHOT_DIR as
/// <screen>__<variant>.png. Needs Debug against the local emulators with the seeded accounts; SEED=1 adds the demo data.
/// A step that fails is written to failures.txt and the tour goes on from a fresh launch.
final class ScreenshotTests: XCTestCase {
    private let app = XCUIApplication()
    private let env = ProcessInfo.processInfo.environment
    private lazy var out = env["SCREENSHOT_DIR"] ?? NSTemporaryDirectory()
    private lazy var variant = env["VARIANT"] ?? "light"

    func testTour() throws {
        continueAfterFailure = true
        var args = ["-AppleLanguages", "(en)"]
        if variant == "rtl" { args += ["-AppleTextDirection", "YES", "-NSForceRightToLeftWritingDirection", "YES"] }
        if env["SEED"] == "1" { args.append("-seedDemoData") }
        app.launchArguments = args
        app.launch()

        step("sign_in") {
            if !self.app.textViews["auth_email"].waitForExistence(timeout: 8) {
                self.tab("Account")
                self.tap(self.button("Sign out"))
            }
            XCTAssertTrue(self.app.textViews["auth_email"].waitForExistence(timeout: 10))
            self.shot("sign_in")
        }
        step("create_account") { self.tap(self.button("Create account")); self.shot("create_account"); self.swipeBack() }
        step("forgot_password") { self.tap(self.button("Forgot password?")); self.shot("forgot_password"); self.swipeBack() }
        step("signing_in") {
            self.app.textViews["auth_email"].tap(); self.app.typeText("demo@test.dev")
            self.app.textViews["auth_password"].tap(); self.app.typeText("demo1234\n")
            XCTAssertTrue(self.button("Overview").waitForExistence(timeout: 20))
            // The demo data is in once Overview has balances to settle (seeding, or the listeners' first load).
            XCTAssertTrue(self.settleButton.waitForExistence(timeout: 60))
        }

        step("overview") { self.shot("overview") }
        step("search") {
            self.tap(self.button("Search everything"))
            self.tap(self.element("Search groups, people and activity")); self.app.typeText("pizza")
            self.hideKeyboard()
            self.shot("search_results")
            self.tap(self.button("Back"))
        }
        step("groups") { self.tab("Groups & People"); self.shot("groups") }
        step("people") { self.tap(self.button("People")); self.shot("people"); self.tap(self.button("Groups")) }
        step("group_detail") {
            self.tap(self.element(beginningWith: "Flatmates")) // cut by the fold, a row is labelled with what shows
            self.shot("group_detail")
            self.tap(self.button("Balances")); self.shot("group_balances"); self.tap(self.button("Back"))
            self.tap(self.button("Group settings")); self.shot("group_settings"); self.tap(self.button("Back"))
        }
        step("expense_detail") {
            self.tap(self.element(containing: "Groceries"))
            self.shot("expense_detail")
            self.tap(self.button("Back")); self.tap(self.button("Back"))
        }
        step("group_composer") { self.tap(self.button("New group")); self.shot("group_composer"); self.tap(self.button("Cancel new group")) }
        step("expense_composer") {
            self.tab("Overview")
            self.tap(self.button("Add expense"))
            self.shot("expense_composer")
            self.tap(self.button("Cancel expense"))
        }
        step("record_payment") {
            self.tab("Overview")
            self.tap(self.settleButton)
            self.shot("record_payment")
            self.tap(self.button("Cancel payment"))
        }
        step("activity") { self.tab("Activity"); self.shot("activity") }
        step("account") { self.tab("Account"); self.shot("account") }
        // Not Notifications: while they are off, its row opens the Settings app.
        for (row, name) in [("Profile", "profile"), ("Default currency", "currency"), ("Appearance", "appearance"),
                            ("Security", "security"), ("Privacy & data", "privacy")] {
            step("account_\(name)") {
                self.tab("Account")
                self.tap(self.app.buttons.matching(NSPredicate(format: "label BEGINSWITH %@", row)).firstMatch)
                self.shot("account_\(name)")
                self.tap(self.button("Back"))
            }
        }
    }

    // MARK: - Steps

    private func step(_ name: String, _ body: () -> Void) {
        let before = testRun?.failureCount ?? 0
        body()
        if (testRun?.failureCount ?? 0) > before {
            let line = "\(variant)\t\(name)\tsee the xcresult\n"
            let url = URL(fileURLWithPath: out).appendingPathComponent("failures.txt")
            if let h = try? FileHandle(forWritingTo: url) { h.seekToEndOfFile(); h.write(line.data(using: .utf8)!); h.closeFile() }
            else { try? line.write(to: url, atomically: true, encoding: .utf8) }
            app.terminate()
            app.launch()
            _ = button("Overview").waitForExistence(timeout: 20)
        }
    }

    private func shot(_ name: String) {
        Thread.sleep(forTimeInterval: 1.2) // let the push animation and the glass settle
        let png = XCUIScreen.main.screenshot().pngRepresentation
        try? png.write(to: URL(fileURLWithPath: out).appendingPathComponent("\(name)__\(variant).png"))
    }

    // MARK: - Finding and tapping (Compose's accessibility tree: a clickable is a button, labels are its text)

    private func button(_ label: String) -> XCUIElement { app.buttons[label].firstMatch }

    private func element(_ label: String) -> XCUIElement {
        app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", label)).firstMatch
    }

    /// Overview's first "Settle up: …" (Compose leaves rows below the fold unlabelled, so the first one on screen).
    private var settleButton: XCUIElement {
        app.buttons.matching(NSPredicate(format: "label BEGINSWITH 'Settle up:'")).firstMatch
    }

    private func element(beginningWith prefix: String) -> XCUIElement {
        app.descendants(matching: .any).matching(NSPredicate(format: "label BEGINSWITH %@", prefix)).firstMatch
    }

    private func element(containing text: String) -> XCUIElement {
        app.buttons.matching(NSPredicate(format: "label CONTAINS %@", text)).firstMatch
    }

    private func tab(_ label: String) {
        // A scrolled screen minimizes the tab bar to one button ("Account. Show all tabs"): open it first.
        if !button(label).waitForExistence(timeout: 2) {
            let minimized = app.buttons.matching(NSPredicate(format: "label ENDSWITH 'Show all tabs'")).firstMatch
            if minimized.exists { minimized.tap() }
        }
        tap(button(label))
    }

    /// Taps [e], scrolling the screen up to bring it in when it's below the fold (large text).
    private func tap(_ e: XCUIElement) {
        _ = e.waitForExistence(timeout: 6)
        var swipes = 0
        while !(e.exists && e.isHittable) && swipes < 5 {
            app.swipeUp(velocity: .slow)
            swipes += 1
            Thread.sleep(forTimeInterval: 2) // a tap during the fling would only stop it
        }
        guard e.exists else { XCTFail("Not found: \(e)"); return }
        e.tap()
        Thread.sleep(forTimeInterval: 0.6)
    }

    /// iOS's back gesture: a drag from the leading edge (the right one right-to-left).
    private func swipeBack() {
        let rtl = variant == "rtl"
        app.coordinate(withNormalizedOffset: CGVector(dx: rtl ? 1 : 0, dy: 0.5))
            .press(forDuration: 0.05, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: rtl ? 0.15 : 0.85, dy: 0.5)))
        Thread.sleep(forTimeInterval: 0.8)
    }

    private func hideKeyboard() {
        // A tap on the top bar's middle (no button there in either direction) clears the focus (MainViewController).
        app.coordinate(withNormalizedOffset: CGVector(dx: 0.6, dy: 0.12)).tap()
        Thread.sleep(forTimeInterval: 0.8)
    }
}
