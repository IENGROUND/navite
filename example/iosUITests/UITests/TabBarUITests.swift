import XCTest

/// 탭 바 최소화(OnScrollDown)와 미니 플레이어(탭 바 액세서리). 둘 다 iOS 26 이상이고, 그 아래에서는
/// 예제의 Settings 화면이 같은 미니 플레이어를 그린다.
final class TabBarUITests: ExampleAppTestCase {
    private let hiddenTabBarRow = "Row 4 · iOS 하단 탭 바 숨김"
    private var isIOS26: Bool { ProcessInfo.processInfo.operatingSystemVersion.majorVersion >= 26 }

    private func requireAccessory() throws {
        try XCTSkipUnless(isIOS26, "탭 바 최소화와 bottomAccessory는 iOS 26 이상")
    }

    private func drag(fromY: CGFloat, toY: CGFloat) {
        at(200, fromY).press(forDuration: 0.05, thenDragTo: at(200, toY), withVelocity: 600, thenHoldForDuration: 0.3)
        pause(1)
    }

    /// 펼친 배치에만 좋아요 버튼이 있다.
    private var isExpanded: Bool { element("좋아요").exists || element("좋아요 취소").exists }

    private func report(_ phase: String) {
        let play = element("재생").exists ? element("재생") : element("일시정지")
        log("CHECK \(phase): expanded=\(isExpanded) player=\(play.exists ? play.frame : .zero) "
            + "home=\(app.buttons["Home"].exists ? app.buttons["Home"].frame : .zero)")
    }

    func testScrollingDownMinimizesTheTabBarAndTheAccessoryGoesInline() throws {
        try requireAccessory()
        launch()
        expectText("Morning Glass", "미니 플레이어")
        XCTAssertTrue(isExpanded, "처음에는 펼친 배치")
        let settings = app.buttons["Settings"]
        XCTAssertTrue(settings.isHittable, "탭 바의 다른 탭")
        report("start")

        drag(fromY: 700, toY: 300)
        report("scrolled down")
        XCTAssertFalse(isExpanded, "탭 바가 줄면 한 줄 배치")
        XCTAssertFalse(settings.exists && settings.isHittable, "줄어든 탭 바에는 선택한 탭만 보임")
        tap("재생")
        expectText("일시정지", "한 줄 배치에서 탭")

        drag(fromY: 300, toY: 750)
        report("scrolled up")
        XCTAssertTrue(element("좋아요").waitForExistence(timeout: 3), "위로 스크롤하면 다시 펼침")
        expectText("일시정지", "재생 상태 유지")
        XCTAssertTrue(settings.isHittable)
    }

    func testTheAccessoryKeepsItsSavedStateUnderAFullScreenCover() throws {
        try requireAccessory()
        launch()
        tap("좋아요")
        expectText("좋아요 취소", "액세서리 안 rememberSaveable")
        tap("다음 곡")
        expectText("Ocean Drive", "앱 상태")

        app.buttons["Settings"].tap()
        tap("소개 보기")
        let cover = app.navigationBars["소개"]
        XCTAssertTrue(cover.waitForExistence(timeout: 5), "전체 화면 커버")
        pause(1)
        XCTAssertFalse(element("Ocean Drive").exists, "커버가 액세서리를 덮음")

        cover.buttons["닫기"].tap()
        XCTAssertFalse(cover.waitForExistence(timeout: 2))
        expectText("Ocean Drive", "커버를 닫은 뒤 앱 상태")
        expectText("좋아요 취소", "커버를 닫은 뒤 rememberSaveable 유지")
    }

    func testOnAScreenThatHidesTheTabBarTheAccessoryStaysBelowTheFloatingButton() throws {
        try requireAccessory()
        launch()
        tap(hiddenTabBarRow)
        expectText("메모 추가", "탭 바를 숨기는 화면의 FAB")
        pause(1)
        report("hidden tab bar")
        XCTAssertFalse(app.buttons["Settings"].isHittable, "탭 바 숨김")
        XCTAssertFalse(isExpanded, "탭 바가 없으면 한 줄 배치로 아래에 남음")
        let fab = element("메모 추가").frame
        let player = element("재생").frame
        log("CHECK fab \(fab) player \(player)")
        XCTAssertLessThanOrEqual(fab.maxY, player.minY, "FAB가 액세서리 위")
        tap("재생")
        expectText("일시정지", "탭 바를 숨긴 화면에서 탭")

        tapBack()
        pause(1.5)
        report("back")
        XCTAssertTrue(isExpanded, "돌아오면 펼친 배치")
        XCTAssertTrue(app.buttons["Settings"].isHittable, "탭 바 복귀")

        tap(hiddenTabBarRow)
        expectText("메모 추가", "다시 push")
        pause(1)
        edgeSwipe(distance: 320, velocity: 1200, hold: 0)
        pause(1.5)
        report("swiped back")
        XCTAssertTrue(isExpanded, "스와이프로 돌아와도 펼친 배치")
        XCTAssertTrue(app.buttons["Settings"].isHittable)
    }

    func testBelowIOS26TheSettingsScreenDrawsThePlayer() throws {
        try XCTSkipIf(isIOS26, "iOS 26 이상은 탭 바 액세서리")
        launch()
        XCTAssertFalse(element("Morning Glass").exists, "탭 바 액세서리 없음")
        app.tabBars.buttons["Settings"].tap()
        expectText("Morning Glass", "Settings 화면의 대체 UI")
        tap("재생")
        expectText("일시정지", "대체 UI에서 재생")
    }

    /// iPhone Duo의 바깥 화면(27.3)에서는 탭 바가 내비게이션 바 버튼과 가장자리 레일을 함께 쓴다. 이 배치에서 강조 탭을
    /// 다시 바꾸면 UIKit이 "View has already been loaned out"으로 앱을 종료했다(순수 UIKit도 같음). 라이브러리는 탭 바를
    /// 잠깐 숨긴 채 바꾼다. 기기와 상관없이 반복 전환과 연타 뒤에 앱이 살아 있는지 본다.
    func testRepeatedSearchTabTogglesKeepTheAppRunning() throws {
        try XCTSkipUnless(ProcessInfo.processInfo.operatingSystemVersion.majorVersion >= 27, "prominentTab은 iOS 27 이상")
        launch()
        // 기기에 따라 버튼이 내비게이션 바 밖의 레일에 있으므로 이름으로 찾는다.
        for label in ["검색 탭 연결", "검색 탭 분리", "검색 탭 연결", "검색 탭 분리"] {
            let button = app.buttons[label].firstMatch
            XCTAssertTrue(button.waitForExistence(timeout: 5), label)
            button.tap()
            pause(1)
            XCTAssertEqual(app.state, .runningForeground, label)
        }
        let button = app.buttons["검색 탭 연결"].firstMatch
        XCTAssertTrue(button.waitForExistence(timeout: 5))
        let point = app.coordinate(withNormalizedOffset: .zero).withOffset(CGVector(dx: button.frame.midX, dy: button.frame.midY))
        point.doubleTap()
        pause(0.3)
        point.doubleTap()
        for _ in 0..<6 { point.tap() }
        pause(1.5)
        XCTAssertEqual(app.state, .runningForeground, "연타 뒤")
    }
}
