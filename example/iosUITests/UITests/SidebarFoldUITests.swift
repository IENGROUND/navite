import XCTest

/// 탭 사이드바(`NativeTabs(sidebar)`)와 접힌 곳 정보(`currentNativeFold`). 예제는 `NativeTabSidebar.Preferred`로
/// 시작하고, MY 화면에서 사이드바 설정을 바꾸고 접힌 곳 상태를 보여준다.
final class SidebarFoldUITests: ExampleAppTestCase {
    private var osVersion: OperatingSystemVersion { ProcessInfo.processInfo.operatingSystemVersion }
    private var isIOS27_1: Bool { osVersion.majorVersion > 27 || (osVersion.majorVersion == 27 && osVersion.minorVersion >= 1) }

    /// 이름이 [title]인 탭 바 버튼과 사이드바 항목(셀) 중 누를 수 있는 것. 둘이 함께 있을 수 있다.
    private func tabItems(_ title: String) -> [XCUIElement] {
        app.descendants(matching: .any).matching(identifier: title).allElementsBoundByIndex
            .filter { ($0.elementType == .button || $0.elementType == .cell) && $0.isHittable }
    }

    private func tapTab(_ title: String, file: StaticString = #filePath, line: UInt = #line) {
        let deadline = Date().addingTimeInterval(5)
        while Date() < deadline {
            if let item = tabItems(title).first {
                item.tap()
                return
            }
            pause(0.2)
        }
        XCTFail("'\(title)' 탭을 누를 수 없음", file: file, line: line)
    }

    /// 이름이 [title]인 탭 항목의 위치. 사이드바 항목은 넓고, 탭 바 버튼은 좁다.
    private func tabFrames(_ title: String) -> [CGRect] {
        tabItems(title).map(\.frame)
    }

    /// 사이드바가 보이면 Home 항목이 화면 왼쪽에 넓게 놓인다.
    private var showsSidebar: Bool {
        tabFrames("Home").contains { $0.width >= 150 && $0.minX < 100 }
    }

    private func report(_ phase: String) {
        log("CHECK \(phase): window=\(app.windows.firstMatch.frame) home=\(tabFrames("Home")) my=\(tabFrames("MY")) "
            + "sidebar=\(showsSidebar) left=\(element("왼쪽 영역").exists ? element("왼쪽 영역").frame : .zero) "
            + "right=\(element("오른쪽 영역").exists ? element("오른쪽 영역").frame : .zero)")
        let shot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        shot.name = phase
        shot.lifetime = .keepAlways
        add(shot)
    }

    private func setHinge(_ angle: CGFloat, _ phase: String) {
        XCUIDevice.shared.hinge?.angle = angle
        pause(3)
        report(phase)
    }

    /// iPhone과 iOS 18.5: 사이드바 설정을 바꿔도 탭 바와 선택한 탭이 그대로다. 접힌 곳은 없다.
    func testOnIPhoneTheSidebarSettingKeepsTheTabBar() throws {
        try XCTSkipIf(UIDevice.current.userInterfaceIdiom == .pad, "iPhone 전용")
        try XCTSkipIf(XCUIDevice.shared.hinge != nil, "폴더블은 testFoldingTheInnerDisplay")
        launch()
        app.tabBars.buttons["MY"].tap()
        expectText("예제 프로필", "MY 탭")
        expectText(isIOS27_1 ? "접힌 곳 없음" : "접힌 곳 정보 없음", "접히지 않는 기기")
        for option in ["None", "Adaptable", "Preferred"] {
            tap(option)
            pause(1)
            report("sidebar \(option)")
            XCTAssertTrue(app.tabBars.buttons["MY"].isSelected, "\(option): MY 선택 유지")
            XCTAssertFalse(showsSidebar, "\(option): 세로 iPhone은 탭 바")
        }
        app.tabBars.buttons["Settings"].tap()
        expectText("Open detail", "설정을 바꾼 뒤 탭 전환")
    }

    /// iPad: Adaptable 이상이면 가로에서 사이드바를 보여주고, 사이드바로 탭을 고른다. None이면 탭 바만 남는다.
    func testOnIPadTheTabsMoveToASidebarInLandscape() throws {
        try XCTSkipUnless(UIDevice.current.userInterfaceIdiom == .pad, "iPad 전용")
        launch()
        XCUIDevice.shared.orientation = .landscapeLeft
        pause(2)
        report("landscape")
        XCTAssertTrue(showsSidebar, "가로 iPad의 사이드바")
        tapTab("Settings")
        expectText("Open detail", "사이드바로 Settings 선택")
        tapTab("Home")
        tap("Row 4 · iOS 하단 탭 바 숨김")
        expectText("메모 추가", "탭 바를 숨기는 화면")
        pause(1)
        report("hidden tab bar")
        // 사이드바에도 내비게이션 바(Edit 버튼)가 있어 화면의 내비게이션 바에서 뒤로 버튼을 찾는다.
        app.navigationBars["Detail 4"].buttons.firstMatch.tap()
        pause(1)
        report("back")
        XCTAssertTrue(showsSidebar, "돌아오면 사이드바")

        // 사이드바 편집: 항목을 끌어 순서를 바꿔도 탭 선택은 같은 탭을 가리킨다.
        tap("Edit")
        pause(1)
        let myCell = app.cells.matching(identifier: "MY").firstMatch
        let homeCell = app.cells.matching(identifier: "Home").firstMatch
        if myCell.exists && homeCell.exists {
            myCell.press(forDuration: 1, thenDragTo: homeCell)
            pause(1)
        }
        report("editing")
        let done = app.navigationBars.buttons.matching(NSPredicate(format: "label IN %@", ["Done", "완료"])).firstMatch
        if done.exists { done.tap() } else { app.navigationBars.buttons.firstMatch.tap() }
        pause(1)
        report("edited")
        tapTab("MY")
        expectText("예제 프로필", "사이드바로 MY 선택")
        tapTab("Home")
        expectText("Row 4 · iOS 하단 탭 바 숨김", "사이드바로 Home 선택")
        tapTab("MY")
        tap("None")
        pause(1.5)
        report("sidebar None")
        XCTAssertFalse(showsSidebar, "None이면 사이드바 없음")
        tapTab("Settings")
        expectText("Open detail", "탭 바로 Settings 선택")
        tapTab("MY")
        tap("Adaptable")
        pause(1.5)
        report("sidebar Adaptable")
        XCTAssertTrue(showsSidebar, "Adaptable이면 가로에서 다시 사이드바")
    }

    /// iPhone Duo(iOS 27.1 이상): 안쪽 화면에서는 Preferred가 사이드바를 띄운다. 반쯤 접으면 접힌 곳 정보가
    /// 바뀌고, 사이드바가 없을 때 MY 화면이 접힌 곳을 기준으로 나뉜다. 접으면 바깥 화면에는 접힌 곳이 없다.
    func testFoldingTheInnerDisplay() throws {
        try XCTSkipIf(XCUIDevice.shared.hinge == nil, "폴더블 전용")
        try XCTSkipUnless(isIOS27_1, "접힌 곳 정보는 iOS 27.1 이상")
        XCUIDevice.shared.hinge?.angle = .pi
        pause(2)
        launch()
        report("flat")
        XCTAssertTrue(showsSidebar, "Preferred: 안쪽 화면의 사이드바")
        tapTab("MY")
        expectText("접힌 곳: 펼침", "펼친 안쪽 화면")
        XCTAssertFalse(element("왼쪽 영역").exists, "펼치면 나누지 않음")

        setHinge(.pi / 2, "half open with sidebar")
        expectText("접힌 곳: 반쯤 접힘", "반쯤 접음")
        XCTAssertFalse(element("왼쪽 영역").exists, "사이드바가 접힌 곳 한쪽을 차지하면 나누지 않음")

        setHinge(.pi, "flat again")
        tap("None")
        pause(1.5)
        report("sidebar None")
        XCTAssertFalse(showsSidebar, "None이면 탭 바")
        setHinge(.pi / 2, "half open without sidebar")
        expectText("왼쪽 영역", "접힌 곳에서 나눈 왼쪽")
        expectText("오른쪽 영역", "접힌 곳에서 나눈 오른쪽")
        let window = app.windows.firstMatch.frame
        XCTAssertLessThan(element("왼쪽 영역").frame.maxX, window.midX, "왼쪽 영역은 접힌 곳 왼쪽")
        XCTAssertGreaterThan(element("오른쪽 영역").frame.minX, window.midX - 30, "오른쪽 영역은 접힌 곳 오른쪽")

        setHinge(0, "closed")
        expectText("접힌 곳 없음", "바깥 화면")
        setHinge(.pi, "opened")
        expectText("접힌 곳: 펼침", "다시 펼친 안쪽 화면")
        XCTAssertFalse(element("왼쪽 영역").exists)
        tap("Preferred")
        pause(1.5)
        report("sidebar Preferred")
        XCTAssertTrue(showsSidebar, "다시 사이드바")
    }

    // MARK: 앱 사이드바 (NativeTabs(sidebar))

    private var windowFrame: CGRect { app.windows.firstMatch.frame }

    /// MY 화면에서 앱 사이드바를 켠다. 탭 사이드바 설정 대신 쓴다.
    private func turnOnAppSidebar() {
        tapTab("MY")
        expectText("예제 프로필", "MY 탭")
        tap("앱 사이드바")
        pause(1.5)
    }

    private func barButton(_ title: String) -> XCUIElement {
        app.navigationBars.buttons.matching(identifier: title).firstMatch
    }

    /// 옆 열의 앱 사이드바가 탭 바와 미니 플레이어를 가리지 않는다. iOS 26부터 오른쪽 열이 사이드바 밑까지
    /// 이어지는데, 탭 바와 액세서리는 그 여백을 따르지 않는다.
    private func assertClearOfAppSidebar(_ phase: String, file: StaticString = #filePath, line: UInt = #line) {
        let edge = element("즐겨찾기").frame.maxX
        // iPad 상단 탭 바의 버튼은 tabBars 아래로 드러나지 않는다. 가려진 버튼도 세도록 isHittable로 거르지 않는다.
        let tabs = app.buttons.matching(identifier: "Home").allElementsBoundByIndex.map(\.frame)
        let player = element("Morning Glass")
        log("CHECK \(phase): sidebarEdge=\(edge) home=\(tabs) player=\(player.exists ? player.frame : .zero)")
        XCTAssertFalse(tabs.isEmpty, "\(phase): 탭 바", file: file, line: line)
        XCTAssertTrue(tabs.allSatisfy { $0.minX >= edge }, "\(phase): 탭 바가 사이드바 밖", file: file, line: line)
        if player.exists {
            XCTAssertGreaterThanOrEqual(player.frame.minX, edge, "\(phase): 미니 플레이어가 사이드바 밖", file: file, line: line)
        }
    }

    /// 서랍이 열렸을 때 어두워진 내비게이션. 누르면 서랍이 닫히는 버튼이고, UIKit의 "사이드바 가리기" 문구를 쓴다.
    private var drawerDim: XCUIElement {
        app.buttons.matching(NSPredicate(format: "label IN %@", ["Hide Sidebar", "사이드바 가리기"])).firstMatch
    }

    /// 열린 서랍: 사이드바가 왼쪽에 있고, 밀려난 내비게이션이 오른쪽에 어둡게 남는다.
    private func assertDrawerOpen(_ phase: String, file: StaticString = #filePath, line: UInt = #line) {
        let title = element("보관함")
        XCTAssertTrue(title.waitForExistence(timeout: 3), "\(phase): 사이드바", file: file, line: line)
        XCTAssertTrue(drawerDim.waitForExistence(timeout: 3), "\(phase): 어두워진 내비게이션", file: file, line: line)
        let dim = drawerDim.frame
        log("CHECK \(phase): window=\(windowFrame) title=\(title.frame) dim=\(dim)")
        // 사이드바 폭: 화면 폭에서 72pt를 뺀 값, 최대 360pt.
        let width = min(windowFrame.width - 72, 360)
        XCTAssertLessThan(title.frame.minX, 130, "\(phase): 사이드바는 왼쪽", file: file, line: line)
        // Compose가 기록한 항목 위치가 화면 안에 있어야 VoiceOver와 탭이 맞는다(18.5에서 닫힌 위치에 남은 적 있음).
        XCTAssertGreaterThanOrEqual(title.frame.minX, 0, "\(phase): 사이드바 항목 위치가 화면 안", file: file, line: line)
        XCTAssertTrue(element("즐겨찾기").isHittable, "\(phase): 사이드바 항목을 누를 수 있음", file: file, line: line)
        XCTAssertGreaterThanOrEqual(dim.minX, title.frame.maxX, "\(phase): 내비게이션이 사이드바 오른쪽으로 밀림", file: file, line: line)
        XCTAssertEqual(dim.minX, width, accuracy: 1, "\(phase): 사이드바 폭만큼 밀림", file: file, line: line)
        XCTAssertEqual(dim.maxX, windowFrame.maxX, accuracy: 1, "\(phase): 화면 오른쪽 끝까지", file: file, line: line)
        XCTAssertFalse(app.tabBars.buttons["MY"].exists, "\(phase): 가려진 탭 바는 VoiceOver에서 빠짐", file: file, line: line)
    }

    private func assertDrawerClosed(_ phase: String, file: StaticString = #filePath, line: UInt = #line) {
        pause(1)
        XCTAssertFalse(element("보관함").exists, "\(phase): 사이드바 숨김", file: file, line: line)
        XCTAssertFalse(drawerDim.exists, "\(phase): 어둡게 한 영역 없음", file: file, line: line)
        expectText("사이드바: 숨김 · 서랍", phase, file: file, line: line)
    }

    /// 일반 iPhone: 앱 사이드바는 왼쪽에서 밀려 나오는 서랍이다. 화면 전체가 오른쪽으로 밀리고 어두워진다.
    /// 앱 버튼과 첫 화면의 가장자리 스와이프로 열고, 항목 선택, 어두운 영역 탭, 왼쪽 스와이프로 닫는다.
    func testOnIPhoneTheAppSidebarSlidesInAsADrawer() throws {
        try XCTSkipIf(UIDevice.current.userInterfaceIdiom == .pad, "iPhone 전용")
        try XCTSkipIf(XCUIDevice.shared.hinge != nil, "폴더블은 testFoldingTheInnerDisplay")
        launch()
        turnOnAppSidebar()
        assertDrawerClosed("처음에는 닫힘")
        XCTAssertFalse(showsSidebar, "탭 바 유지")

        barButton("사이드바 보기").tap()
        pause(1)
        report("opened by the app")
        assertDrawerOpen("앱 버튼")
        tap("즐겨찾기")
        expectText("보관함: 즐겨찾기", "고른 항목")
        assertDrawerClosed("고르면 닫힘")

        barButton("사이드바 보기").tap()
        pause(1)
        assertDrawerOpen("다시 엶")
        drawerDim.tap()
        assertDrawerClosed("어두운 영역을 눌러 닫음")

        edgeSwipe(distance: 260, velocity: 600, hold: 0.1)
        pause(1)
        report("opened by the edge swipe")
        assertDrawerOpen("가장자리 스와이프")
        let sidebar = element("보관함").coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).withOffset(CGVector(dx: 120, dy: 80))
        sidebar.press(forDuration: 0.05, thenDragTo: sidebar.withOffset(CGVector(dx: -240, dy: 0)),
                      withVelocity: XCUIGestureVelocity(800), thenHoldForDuration: 0.05)
        assertDrawerClosed("왼쪽으로 밀어 닫음")

        // 푸시한 화면의 가장자리 스와이프는 서랍이 아니라 뒤로 가기다.
        app.tabBars.buttons["Home"].tap()
        tap("Row 3")
        XCTAssertTrue(app.navigationBars["Detail 3"].waitForExistence(timeout: 5), "Detail 3")
        edgeSwipe(distance: 260, velocity: 600, hold: 0.1)
        pause(1.5)
        report("edge swipe on a pushed screen")
        XCTAssertFalse(app.navigationBars["Detail 3"].exists, "뒤로 감")
        XCTAssertFalse(element("보관함").exists, "서랍은 열리지 않음")
        expectText("Row 3", "Home 첫 화면")

        app.tabBars.buttons["MY"].tap()
        tap("앱 사이드바")
        pause(1)
        XCTAssertFalse(barButton("사이드바 보기").exists, "끄면 버튼도 빠짐")
        edgeSwipe(distance: 260, velocity: 600, hold: 0.1)
        pause(1)
        XCTAssertFalse(element("보관함").exists, "끄면 스와이프로도 열리지 않음")
        app.tabBars.buttons["Settings"].tap()
        expectText("Open detail", "끈 뒤 탭 전환")
    }

    /// 넓은 iPhone(Air, Pro Max): 가로로 돌리면 열린 서랍이 내비게이션 옆 열이 되고, 세로로 돌아오면 닫힌
    /// 서랍이 된다. 가로도 좁은 iPhone(iPhone 17 등)은 서랍이 열린 채 가로 폭에 맞춘다.
    func testRotatingAnIPhoneKeepsTheAppSidebarWhereItFits() throws {
        try XCTSkipIf(UIDevice.current.userInterfaceIdiom == .pad, "iPhone 전용")
        try XCTSkipIf(XCUIDevice.shared.hinge != nil, "폴더블은 testFoldingTheInnerDisplay")
        launch()
        turnOnAppSidebar()
        barButton("사이드바 보기").tap()
        pause(1)
        assertDrawerOpen("세로")
        XCUIDevice.shared.orientation = .landscapeLeft
        pause(2.5)
        report("landscape")
        let wide = windowFrame.width >= 900
        log("CHECK landscape width=\(windowFrame.width) wide=\(wide) title=\(element("보관함").frame)")
        XCTAssertTrue(element("보관함").exists, "가로에서도 사이드바가 보임")
        if wide {
            XCTAssertLessThan(element("보관함").frame.minX, 300, "옆 열")
            XCTAssertTrue(barButton("사이드바 숨기기").exists, "옆 열이 보이는 상태")
            assertClearOfAppSidebar("landscape")
            XCUIDevice.shared.orientation = .portrait
            pause(2.5)
            report("portrait again")
            assertDrawerClosed("세로(좁은 화면)는 닫힌 서랍")
        } else {
            assertDrawerOpen("가로 서랍")
            drawerDim.tap()
            pause(1)
            report("landscape closed")
            assertDrawerClosed("가로에서 닫음")
        }
    }

    /// iPad: 앱 사이드바는 내비게이션 옆 열에 붙는다. 항목을 골라도 남고, 앱 버튼과 UIKit 버튼으로 숨긴다.
    /// 숨긴 상태는 회전해도 유지되고, 끄면 탭 사이드바로 돌아온다.
    func testOnIPadTheAppSidebarSitsBesideTheTabs() throws {
        try XCTSkipUnless(UIDevice.current.userInterfaceIdiom == .pad, "iPad 전용")
        launch()
        XCUIDevice.shared.orientation = .landscapeLeft
        pause(2)
        turnOnAppSidebar()
        report("app sidebar")
        expectText("보관함", "옆 열의 앱 사이드바")
        XCTAssertLessThan(element("보관함").frame.minX, 120, "왼쪽 열")
        XCTAssertFalse(showsSidebar, "탭 사이드바 대신 앱 사이드바")
        expectText("사이드바: 보임 · 옆 열", "보이는 상태")
        assertClearOfAppSidebar("app sidebar")
        tap("즐겨찾기")
        expectText("보관함: 즐겨찾기", "고른 항목")
        XCTAssertTrue(element("보관함").exists, "옆 열은 고른 뒤에도 남음")
        tapTab("Settings")
        expectText("Open detail", "앱 사이드바와 함께 탭 전환")
        XCTAssertTrue(element("보관함").exists, "탭을 바꿔도 남음")
        tapTab("MY")

        barButton("사이드바 숨기기").tap()
        pause(1.5)
        report("hidden by the app")
        expectText("사이드바: 숨김 · 옆 열", "앱 버튼으로 숨김")
        barButton("사이드바 보기").tap()
        pause(1.5)
        expectText("사이드바: 보임 · 옆 열", "앱 버튼으로 보임")

        let systemHide = app.buttons.matching(NSPredicate(format: "label IN %@", ["Hide Sidebar", "사이드바 가리기"])).firstMatch
        XCTAssertTrue(systemHide.waitForExistence(timeout: 3), "UIKit의 숨기기 버튼")
        systemHide.tap()
        pause(1.5)
        report("hidden by UIKit")
        expectText("사이드바: 숨김 · 옆 열", "UIKit 버튼으로 숨기면 상태가 따라옴")
        XCUIDevice.shared.orientation = .portrait
        pause(2)
        report("portrait")
        expectText("사이드바: 숨김 · 옆 열", "회전해도 숨김 유지")
        barButton("사이드바 보기").tap()
        pause(1.5)
        expectText("보관함", "세로에서 다시 보임")
        XCTAssertLessThan(element("보관함").frame.minX, 120, "세로에서도 옆 열")
        assertClearOfAppSidebar("portrait shown")

        tap("앱 사이드바")
        pause(1.5)
        XCTAssertFalse(element("보관함").exists, "끄면 앱 사이드바 없음")
        XCUIDevice.shared.orientation = .landscapeLeft
        pause(2)
        report("tab sidebar again")
        XCTAssertTrue(showsSidebar, "탭 사이드바(Preferred)로 돌아옴")
    }
}
