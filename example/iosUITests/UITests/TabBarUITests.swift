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

    /// MY 화면의 "Home 탭을 왼쪽에 분리"(prominentTabPlacement). 검색 탭을 빼고 Home을 강조한다. 탭 사이드바가 None인
    /// iOS 27 이상 iPhone에서만 바뀐다.
    func testTheProminentTabMovesToTheLeadingEnd() throws {
        try XCTSkipIf(UIDevice.current.userInterfaceIdiom == .pad, "iPhone 전용")
        try XCTSkipUnless(ProcessInfo.processInfo.operatingSystemVersion.majorVersion >= 27, "prominentTab은 iOS 27 이상")
        try XCTSkipIf(XCUIDevice.shared.hinge != nil, "세로 막대는 testAVerticalTabBarKeepsTheProminentTabLast")
        launch()
        let titles = ["Home", "Settings", "MY"]
        func tab(_ title: String) -> XCUIElement { app.buttons[title].firstMatch }
        func report(_ phase: String) {
            pause(1)
            log("CHECK \(phase): " + (titles + ["Search"]).filter { tab($0).exists }.map { "\($0)=\(tab($0).frame)" }.joined(separator: " "))
            let shot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
            shot.name = phase
            shot.lifetime = .keepAlways
            add(shot)
        }
        func assertLeading(_ phase: String) {
            report(phase)
            let positions = titles.map { tab($0).frame.midX }
            XCTAssertEqual(positions, positions.sorted(), "\(phase): Home이 앞, 나머지는 앱의 순서")
            XCTAssertFalse(tab("Search").exists, phase)
        }
        tab("MY").tap()
        expectText("예제 프로필", "MY 탭")
        tap("None")
        report("trailing")
        for round in 1...3 {
            tap("Home 탭을 왼쪽에 분리")
            assertLeading("leading \(round)")
            XCTAssertTrue(tab("MY").isSelected, "선택한 탭 유지")
            expectText("예제 프로필", "MY 화면 유지")
            if round == 3 { break }
            tap("Home 탭을 왼쪽에 분리")
            report("trailing \(round)")
            XCTAssertTrue(tab("Search").exists, "검색 탭이 돌아옴")
            XCTAssertTrue(tab("MY").isSelected, "선택한 탭 유지")
        }
        for title in ["Settings", "Home", "MY", "Home"] {
            tab(title).tap()
            XCTAssertTrue(app.navigationBars[title].waitForExistence(timeout: 5), "\(title) 탭으로 이동")
        }
        // 줄어든 탭 바에서는 액세서리가 왼쪽 Home 버튼과 화면 끝 사이에 한 줄로 들어간다.
        drag(fromY: 700, toY: 300)
        report("minimized with the accessory")
        XCTAssertFalse(isExpanded, "한 줄 배치")
        let play = element("재생").frame
        log("CHECK inline accessory: play \(play)")
        XCTAssertGreaterThan(play.minX, 76, "왼쪽 원형 버튼 뒤")
        XCTAssertLessThanOrEqual(play.maxX, app.frame.maxX - 76, "오른쪽 원형 버튼 앞")
        tap("재생")
        expectText("일시정지", "한 줄 배치에서 탭")
        drag(fromY: 300, toY: 750)
        assertLeading("expanded again with the accessory")
        XCTAssertTrue(isExpanded, "다시 펼친 배치")
        app.navigationBars.buttons["미니 플레이어 끄기"].tap()
        pause(1)
        drag(fromY: 700, toY: 300)
        report("minimized without the accessory")
        XCTAssertFalse(tab("Settings").exists && tab("Settings").isHittable, "액세서리가 없으면 줄어듦")
        drag(fromY: 300, toY: 750)
        app.navigationBars.buttons["미니 플레이어 켜기"].tap()
        // 탭 바를 숨기는 화면에 다녀와도 배치가 유지된다.
        tap(hiddenTabBarRow)
        pause(1.5)
        tapBack()
        XCTAssertTrue(app.navigationBars["Home"].waitForExistence(timeout: 5))
        assertLeading("after a hidden tab bar")
        // 사이드바를 쓰면 무시한다.
        tab("MY").tap()
        tap("Adaptable")
        report("with a tab sidebar")
        XCTAssertGreaterThan(tab("Home").frame.maxY + tab("Home").frame.maxX, tab("MY").frame.maxX, "끝으로 돌아감")
        XCTAssertEqual(app.state, .runningForeground)
    }

    private func attachScreenshot(_ name: String) {
        let shot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        shot.name = name
        shot.lifetime = .keepAlways
        add(shot)
    }

    private func openPlayground() {
        launch()
        app.buttons["Settings"].firstMatch.tap()
        tap("탭 바 실험")
        XCTAssertTrue(app.navigationBars["탭 바 실험"].waitForExistence(timeout: 5))
        pause(1)
    }

    /// 탭 바 실험 화면: 맨 아래에서 시작하는 역방향 목록에서 OnScrollUp은 위로 스크롤할 때 줄고, 맨 아래로 돌아오면 펼친다.
    /// 일반 방향의 OnScrollDown은 그 반대다.
    func testThePlaygroundMinimizesTheTabBarInBothListDirections() throws {
        try requireAccessory()
        openPlayground()
        expectText("메시지 60", "역방향은 최신 메시지에서 시작")
        tap("OnScrollUp")
        attachScreenshot("reversed")
        XCTAssertTrue(isExpanded, "처음에는 펼친 배치")
        drag(fromY: 300, toY: 600)
        report("reversed, scrolled up")
        attachScreenshot("reversed scrolled up")
        XCTAssertFalse(isExpanded, "위로 스크롤하면 줄어듦")
        for _ in 0..<2 { app.swipeUp(velocity: .fast) }
        pause(1.5)
        report("reversed, back at the bottom")
        XCTAssertTrue(isExpanded, "맨 아래로 돌아오면 펼침")

        tap("일반")
        expectText("메시지 1", "일반 방향은 첫 메시지에서 시작")
        tap("OnScrollDown")
        attachScreenshot("normal")
        drag(fromY: 650, toY: 300)
        report("normal, scrolled down")
        XCTAssertFalse(isExpanded, "아래로 스크롤하면 줄어듦")
        drag(fromY: 300, toY: 700)
        XCTAssertTrue(isExpanded, "위로 스크롤하면 펼침")
    }

    /// 입력창과 상태 줄은 줄어든 탭 바의 한 줄 액세서리 위로 내려오고, 펼치면 처음 자리로 돌아온다. 그 자리에서 터치도 받는다.
    func testTheComposerFollowsTheMinimizedTabBar() throws {
        try requireAccessory()
        openPlayground()
        tap("OnScrollUp")
        tap("입력창")
        XCTAssertTrue(element("보내기").waitForExistence(timeout: 5), "입력창")
        tap("상태 줄")
        expectText("상대방이 입력하고 있습니다", "상태 줄")
        pause(1)
        func check(_ phase: String) -> CGRect {
            let send = element("보내기").frame
            let status = element("상대방이 입력하고 있습니다").frame
            let play = (element("재생").exists ? element("재생") : element("일시정지")).frame
            log("CHECK \(phase): send \(send) status \(status) play \(play)")
            attachScreenshot(phase)
            XCTAssertLessThan(status.maxY, send.minY, "\(phase): 상태 줄이 입력창 위")
            XCTAssertLessThan(send.maxY, play.minY, "\(phase): 입력창이 미니 플레이어 위")
            return send
        }
        let expanded = check("composer expanded")
        drag(fromY: 300, toY: 550)
        XCTAssertFalse(isExpanded, "위로 스크롤하면 줄어듦")
        let minimized = check("composer minimized")
        XCTAssertGreaterThan(minimized.minY, expanded.minY + 30, "탭 바가 줄면 내려옴")
        at(minimized.minX - 80, minimized.midY).tap()
        XCTAssertTrue(app.keyboards.firstMatch.waitForExistence(timeout: 5), "내려온 입력창에서 탭")
        pause(1)
        drag(fromY: 300, toY: 850)
        XCTAssertTrue(app.keyboards.firstMatch.waitForNonExistence(timeout: 5), "끌어내려 키보드를 닫음")
        XCTAssertEqual(check("composer after the keyboard").minY, minimized.minY, accuracy: 1, "줄어든 탭 바 위로 돌아옴")
        for _ in 0..<2 { app.swipeUp(velocity: .fast) }
        pause(1.5)
        XCTAssertTrue(isExpanded, "맨 아래로 돌아오면 펼침")
        XCTAssertEqual(check("composer expanded again").minY, expanded.minY, accuracy: 1, "처음 자리로 돌아옴")
    }

    /// 탭 바 실험 화면의 값이 탭 바와 입력창에 적용되고, 바꾸는 동안 화면이 유지된다.
    func testThePlaygroundAppliesItsOptions() {
        openPlayground()
        tap("입력창")
        XCTAssertTrue(element("보내기").waitForExistence(timeout: 5), "입력창")
        tap("상태 줄")
        expectText("상대방이 입력하고 있습니다", "입력창 액세서리")
        tap("12.dp")
        pause(1)
        attachScreenshot("composer")
        let send = element("보내기").frame
        log("CHECK composer: send \(send) settings \(app.buttons["Settings"].firstMatch.frame)")
        XCTAssertLessThanOrEqual(send.maxY, app.buttons["Settings"].firstMatch.frame.minY, "입력창이 탭 바 위")
        XCTAssertLessThan(element("상대방이 입력하고 있습니다").frame.maxY, send.minY, "상태 줄이 입력창 위")
        tap("입력창")
        XCTAssertTrue(element("보내기").waitForNonExistence(timeout: 5), "입력창 제거")

        // 기본값(검색 탭 강조, 사이드바 Preferred)에서 Leading만 눌러도 검색 탭이 왼쪽에 떨어진다.
        tap("Leading")
        pause(1)
        attachScreenshot("leading search")
        func tabFrame(_ title: String) -> CGRect { app.buttons[title].firstMatch.frame }
        log("CHECK leading search: \(["Search", "Home", "Settings", "MY"].map(tabFrame))")
        if ProcessInfo.processInfo.operatingSystemVersion.majorVersion >= 27 {
            let positions = ["Search", "Home", "Settings", "MY"].map { tabFrame($0).midX }
            XCTAssertEqual(positions, positions.sorted(), "검색이 왼쪽, 나머지는 앱의 순서")
        }
        app.buttons["Search"].firstMatch.tap()
        XCTAssertTrue(app.navigationBars["Search"].waitForExistence(timeout: 5), "검색 탭으로 이동")
        expectText("Result 1", "검색 화면")
        app.buttons["Settings"].firstMatch.tap()
        XCTAssertTrue(app.navigationBars["탭 바 실험"].waitForExistence(timeout: 5), "실험 화면 유지")
        tap("Home 탭")
        XCTAssertTrue(app.buttons["Search"].firstMatch.waitForNonExistence(timeout: 5), "Home을 강조하면 검색 탭 제거")
        pause(1)
        attachScreenshot("leading")
        let home = app.buttons["Home"].firstMatch.frame
        let settings = app.buttons["Settings"].firstMatch.frame
        log("CHECK leading: home \(home) settings \(settings)")
        XCTAssertLessThan(home.midX, settings.midX)
        tap("검색 탭")
        XCTAssertTrue(app.buttons["Search"].firstMatch.waitForExistence(timeout: 5), "검색 탭 복귀")
        XCTAssertTrue(app.navigationBars["탭 바 실험"].exists, "화면 유지")
    }

    /// iPhone Duo의 세로 막대는 탭 바의 방향을 따르지 않는다. 강조 탭은 UIKit처럼 끝에 있고, 나머지는 앱의 순서다.
    func testAVerticalTabBarKeepsTheProminentTabLast() throws {
        try XCTSkipIf(XCUIDevice.shared.hinge == nil, "폴더블 전용")
        func setHinge(_ angle: CGFloat) {
            XCUIDevice.shared.hinge?.angle = angle
            pause(3)
        }
        func check(_ phase: String, selected: String = "MY") {
            pause(1)
            let shot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
            shot.name = phase
            shot.lifetime = .keepAlways
            add(shot)
            let frames = ["Settings", "MY", "Home"].map { app.buttons[$0].firstMatch }.map { $0.exists ? $0.frame : .zero }
            log("CHECK \(phase): Settings, MY, Home = \(frames)")
            XCTAssertEqual(frames.map(\.midY), frames.map(\.midY).sorted(), phase)
            XCTAssertLessThan(frames[0].midY, frames[1].midY, "\(phase): 세로 막대")
            XCTAssertTrue(app.buttons[selected].firstMatch.isSelected, "\(phase): 선택한 탭 유지")
        }
        defer { setHinge(0) }
        setHinge(0)
        launch()
        app.buttons["MY"].firstMatch.tap()
        tap("None")
        for round in 1...2 {
            tap("Home 탭을 왼쪽에 분리")
            check("outer \(round)")
            if round == 1 { tap("Home 탭을 왼쪽에 분리") }
        }
        setHinge(.pi)
        check("inner")
        setHinge(0)
        check("outer again")
        app.buttons["Home"].firstMatch.tap()
        check("home", selected: "Home")
        XCTAssertEqual(app.state, .runningForeground)
    }
}
