import XCTest

/// 미니 플레이어(탭 바 액세서리)를 눌러 높이를 늘리고 줄인다(`NativeTabs(bottomAccessoryHeight)`). iOS 26 이상에서만 적용된다.
final class AccessoryUITests: ExampleAppTestCase {
    private let expandedHeight: CGFloat = 160
    private var isIOS26: Bool { ProcessInfo.processInfo.operatingSystemVersion.majorVersion >= 26 }

    private var title: XCUIElement { element("Morning Glass") }
    private var play: XCUIElement { element("재생").exists ? element("재생") : element("일시정지") }
    /// 확장한 미니 플레이어의 곡 목록 첫 줄과 마지막 줄.
    private var firstTrack: XCUIElement { element("1. Morning Glass") }
    private var lastTrack: XCUIElement { element("3. Night Shift") }
    private var settingsTab: XCUIElement { app.buttons["Settings"].firstMatch }

    private func requireAccessory() throws {
        try XCTSkipUnless(isIOS26, "bottomAccessory는 iOS 26 이상")
    }

    private func drag(fromY: CGFloat, toY: CGFloat) {
        at(200, fromY).press(forDuration: 0.05, thenDragTo: at(200, toY), withVelocity: 600, thenHoldForDuration: 0.3)
        pause(1)
    }

    private func report(_ phase: String) {
        log("CHECK \(phase): title \(title.exists ? title.frame : .zero) play \(play.exists ? play.frame : .zero) "
            + "last \(lastTrack.exists ? lastTrack.frame : .zero) settings \(settingsTab.exists ? settingsTab.frame : .zero)")
        let shot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        shot.name = phase
        shot.lifetime = .keepAlways
        add(shot)
    }

    /// 확장한 모양: 곡 목록이 보이고, 재생 버튼이 접은 자리보다 늘어난 높이만큼 위에 있다.
    private func assertExpanded(_ phase: String, collapsedPlayY: CGFloat, file: StaticString = #filePath, line: UInt = #line) {
        XCTAssertTrue(firstTrack.waitForExistence(timeout: 5), "\(phase): 곡 목록", file: file, line: line)
        pause(0.8)
        report(phase)
        XCTAssertEqual(play.frame.midY, collapsedPlayY - (expandedHeight - 48), accuracy: 1, "\(phase): 위로 늘어남", file: file, line: line)
        XCTAssertLessThan(lastTrack.frame.maxY, settingsTab.frame.minY, "\(phase): 탭 바 위", file: file, line: line)
    }

    private func assertCollapsed(_ phase: String, playY: CGFloat, file: StaticString = #filePath, line: UInt = #line) {
        XCTAssertTrue(firstTrack.waitForNonExistence(timeout: 5), "\(phase): 곡 목록 없음", file: file, line: line)
        pause(0.8)
        report(phase)
        XCTAssertEqual(play.frame.midY, playY, accuracy: 1, "\(phase): 시스템 높이", file: file, line: line)
    }

    func testTappingTheTrackExpandsAndCollapsesThePlayer() throws {
        try requireAccessory()
        launch()
        XCTAssertTrue(title.waitForExistence(timeout: 5))
        let playY = play.frame.midY
        report("collapsed")
        title.tap()
        assertExpanded("expanded", collapsedPlayY: playY)

        // 버튼은 시스템 높이보다 위, 늘어난 부분에 있다.
        element("다음 곡").tap()
        expectText("Ocean Drive", "늘어난 부분의 다음 곡")
        element("재생").tap()
        expectText("일시정지", "늘어난 부분의 재생")
        element("좋아요").tap()
        expectText("좋아요 취소", "늘어난 부분의 좋아요")
        XCTAssertTrue(app.navigationBars["Home"].exists, "아래 목록은 눌리지 않음")

        element("Ocean Drive").tap()
        assertCollapsed("collapsed again", playY: playY)
        expectText("좋아요 취소", "접어도 유지")

        // 움직이는 도중에 다시 눌러도 마지막 요청으로 끝난다.
        for _ in 0..<3 { at(100, play.frame.midY).tap() }
        assertExpanded("tapped while it moves", collapsedPlayY: playY)

        // 액세서리 밖의 터치는 화면이 받는다.
        at(200, 560).tap()
        XCTAssertTrue(app.navigationBars["Home"].waitForNonExistence(timeout: 5), "바로 위의 행")
        pause(1)
        assertExpanded("on the pushed screen", collapsedPlayY: playY)
    }

    func testExpandingFromTheInlinePlayerExpandsTheTabBarAndKeepsIt() throws {
        try requireAccessory()
        launch()
        let playY = play.frame.midY
        drag(fromY: 700, toY: 300)
        report("inline")
        XCTAssertFalse(element("다음 곡").exists, "한 줄 배치")
        XCTAssertGreaterThan(play.frame.midY, playY + 30)

        title.tap()
        assertExpanded("expanded from inline", collapsedPlayY: playY)
        XCTAssertTrue(settingsTab.isHittable, "탭 바가 펼쳐짐")

        drag(fromY: 550, toY: 200)
        assertExpanded("scrolled down while expanded", collapsedPlayY: playY)
        XCTAssertTrue(settingsTab.isHittable, "확장 중에는 줄어들지 않음")

        title.tap()
        assertCollapsed("collapsed", playY: playY)
        XCTAssertTrue(settingsTab.isHittable, "접어도 다음 스크롤까지 펼친 탭 바")
        drag(fromY: 700, toY: 300)
        report("minimizes again")
        XCTAssertFalse(element("다음 곡").exists, "접은 뒤에는 다시 줄어듦")
    }

    func testTheComposerStaysAboveTheExpandedPlayer() throws {
        try requireAccessory()
        launch()
        settingsTab.tap()
        tap("탭 바 실험")
        tap("입력창")
        XCTAssertTrue(element("보내기").waitForExistence(timeout: 5))
        tap("상태 줄")
        pause(1)
        let playY = play.frame.midY
        let collapsed = element("보내기").frame
        title.tap()
        assertExpanded("composer above the expanded player", collapsedPlayY: playY)
        let expanded = element("보내기").frame
        log("CHECK composer collapsed \(collapsed) expanded \(expanded)")
        XCTAssertEqual(collapsed.midY - expanded.midY, expandedHeight - 48, accuracy: 1, "입력창이 같은 만큼 올라감")
        XCTAssertLessThan(expanded.maxY, play.frame.minY)
        title.tap()
        assertCollapsed("composer back", playY: playY)
        XCTAssertEqual(element("보내기").frame.midY, collapsed.midY, accuracy: 1)
    }

    /// 입력창 위의 상태 줄에서 시작한 드래그는 뒤의 목록을 스크롤하지 않는다. 확장해서 입력창이 올라간 뒤에도 같다.
    func testDraggingOnTheComposerDoesNotScrollTheList() {
        launch()
        settingsTab.tap()
        tap("탭 바 실험")
        tap("입력창")
        XCTAssertTrue(element("보내기").waitForExistence(timeout: 5))
        tap("상태 줄")
        pause(1)
        func scrolled(fromY y: CGFloat) -> CGFloat {
            let label = element("탭 바 최소화")
            let before = label.frame.midY
            at(200, y).press(forDuration: 0.05, thenDragTo: at(200, y + 90), withVelocity: 300, thenHoldForDuration: 0.5)
            pause(1)
            return label.frame.midY - before
        }
        func check(_ phase: String) {
            let status = element("상대방이 입력하고 있습니다").frame
            XCTAssertEqual(scrolled(fromY: status.midY), 0, accuracy: 1, "\(phase): 상태 줄에서 드래그")
            XCTAssertGreaterThan(scrolled(fromY: status.minY - 80), 30, "\(phase): 바로 위의 목록에서 드래그")
        }
        check("collapsed")
        guard isIOS26 else { return }
        title.tap()
        XCTAssertTrue(firstTrack.waitForExistence(timeout: 5), "확장")
        pause(1)
        check("expanded")
    }

    func testAScreenThatHidesTheTabBarShowsThePlayerAtTheSystemHeight() throws {
        try requireAccessory()
        launch()
        let playY = play.frame.midY
        title.tap()
        assertExpanded("home", collapsedPlayY: playY)
        for row in ["Row 4 · iOS 하단 탭 바 숨김", "Row 5"] {
            let cell = app.descendants(matching: .any).matching(NSPredicate(format: "label BEGINSWITH %@", row)).firstMatch
            XCTAssertTrue(cell.waitForExistence(timeout: 5), row)
            cell.tap()
            XCTAssertTrue(firstTrack.waitForNonExistence(timeout: 5), "\(row): 확장한 모양 없음")
            pause(1)
            report("\(row) pushed")
            if row.hasPrefix("Row 4") {
                XCTAssertGreaterThan(play.frame.midY, playY, "화면 아래에 시스템 높이로 남음")
                XCTAssertLessThan(element("메모 추가").frame.maxY, play.frame.minY, "FAB가 바로 위")
                XCTAssertGreaterThan(element("메모 추가").frame.maxY, play.frame.minY - 60, "늘어난 여백이 남지 않음")
            } else {
                XCTAssertFalse(play.exists, "액세서리를 숨기는 화면")
            }
            edgeSwipe(distance: 90, velocity: 200, hold: 0.5)
            pause(1.5)
            report("\(row) cancelled swipe")
            XCTAssertFalse(firstTrack.exists, "\(row): 취소하면 그대로")
            edgeSwipe(distance: 320, velocity: 1200, hold: 0)
            pause(1)
            assertExpanded("\(row) swiped back", collapsedPlayY: playY)
            XCTAssertTrue(settingsTab.isHittable)
        }
    }

    func testTheHeightSurvivesTabsCoversSheetsRotationAndRemoval() throws {
        try requireAccessory()
        launch()
        let playY = play.frame.midY
        title.tap()
        assertExpanded("home", collapsedPlayY: playY)
        settingsTab.tap()
        assertExpanded("another tab", collapsedPlayY: playY)
        tap("소개 보기")
        let cover = app.navigationBars["소개"]
        XCTAssertTrue(cover.waitForExistence(timeout: 5))
        cover.buttons["닫기"].tap()
        XCTAssertTrue(cover.waitForNonExistence(timeout: 5))
        assertExpanded("after a cover", collapsedPlayY: playY)
        element("다음 곡").tap()
        expectText("Ocean Drive", "커버 뒤의 터치")

        app.buttons["Home"].firstMatch.tap()
        pause(1)
        XCUIDevice.shared.orientation = .landscapeLeft
        pause(2)
        report("landscape")
        XCUIDevice.shared.orientation = .portrait
        pause(1)
        assertExpanded("rotated back", collapsedPlayY: playY)

        app.navigationBars.buttons["미니 플레이어 끄기"].tap()
        XCTAssertTrue(play.waitForNonExistence(timeout: 5))
        report("removed")
        app.navigationBars.buttons["미니 플레이어 켜기"].tap()
        assertExpanded("back after null", collapsedPlayY: playY)
    }

    func testBelowIOS26TheHeightIsIgnored() throws {
        try XCTSkipIf(isIOS26, "iOS 26 이상은 탭 바 액세서리")
        launch()
        app.tabBars.buttons["Settings"].tap()
        expectText("Morning Glass", "Settings 화면의 대체 UI")
        title.tap()
        pause(1)
        XCTAssertFalse(firstTrack.exists, "대체 UI는 확장하지 않음")
        XCTAssertTrue(settingsTab.isHittable)
        XCTAssertEqual(app.state, .runningForeground)
    }
}
