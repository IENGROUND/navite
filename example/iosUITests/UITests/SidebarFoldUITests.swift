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

    /// 좁은 화면: 앱 사이드바가 없고, 앱은 사이드바 버튼 대신 보관함 메뉴 버튼을 둔다.
    private func assertNoAppSidebar(_ phase: String, file: StaticString = #filePath, line: UInt = #line) {
        expectText("사이드바: 좁은 화면이라 없음", phase, file: file, line: line)
        XCTAssertFalse(element("보관함").exists, "\(phase): 사이드바 없음", file: file, line: line)
        XCTAssertFalse(barButton("사이드바 보기").exists, "\(phase): 사이드바 버튼 없음", file: file, line: line)
        XCTAssertFalse(barButton("사이드바 숨기기").exists, "\(phase): 사이드바 버튼 없음", file: file, line: line)
        XCTAssertTrue(barButton("보관함 선택").exists, "\(phase): 보관함 메뉴 버튼", file: file, line: line)
        XCTAssertTrue(app.tabBars.buttons["MY"].exists, "\(phase): 탭 바", file: file, line: line)
    }

    /// 내비게이션 바의 보관함 메뉴(UIMenu)에서 [folder]를 고른다.
    private func pickFolderFromMenu(_ folder: String, file: StaticString = #filePath, line: UInt = #line) {
        barButton("보관함 선택").tap()
        let item = app.buttons.matching(NSPredicate(format: "label == %@", folder)).firstMatch
        XCTAssertTrue(item.waitForExistence(timeout: 3), "메뉴 항목 '\(folder)'", file: file, line: line)
        report("folder menu")
        item.tap()
        pause(1)
    }

    /// 일반 iPhone: 좁은 화면에는 UIKit의 옆 사이드바가 없으므로 앱 사이드바를 띄우지 않는다. 같은 보관함은
    /// 내비게이션 바 메뉴로 고른다. 사이드바를 선언해도 탭 전환, push, 가장자리 스와이프 뒤로 가기는 그대로다.
    func testOnANarrowIPhoneTheAppSidebarIsNotShown() throws {
        try XCTSkipIf(UIDevice.current.userInterfaceIdiom == .pad, "iPhone 전용")
        try XCTSkipIf(XCUIDevice.shared.hinge != nil, "폴더블은 testFoldingTheInnerDisplay")
        launch()
        turnOnAppSidebar()
        report("app sidebar on")
        assertNoAppSidebar("세로")
        pickFolderFromMenu("즐겨찾기")
        expectText("보관함: 즐겨찾기", "메뉴로 고른 보관함")
        edgeSwipe(distance: 260, velocity: 600, hold: 0.1)
        pause(1)
        XCTAssertFalse(element("보관함").exists, "첫 화면의 가장자리 스와이프로도 열리지 않음")

        app.tabBars.buttons["Home"].tap()
        tap("Row 3")
        XCTAssertTrue(app.navigationBars["Detail 3"].waitForExistence(timeout: 5), "Detail 3")
        edgeSwipe(distance: 320, velocity: 1200, hold: 0)
        pause(1.5)
        report("edge swipe on a pushed screen")
        XCTAssertFalse(app.navigationBars["Detail 3"].exists, "뒤로 감")
        expectText("Row 3", "Home 첫 화면")

        app.tabBars.buttons["MY"].tap()
        tap("앱 사이드바")
        pause(1)
        XCTAssertFalse(element("사이드바: 좁은 화면이라 없음").exists, "끄면 상태 문구도 빠짐")
        app.tabBars.buttons["Settings"].tap()
        expectText("Open detail", "끈 뒤 탭 전환")
    }

    /// 넓은 iPhone(Air, Pro Max): 가로에서만 내비게이션 옆 열에 앱 사이드바가 보이고, 세로에서는 없다. 가로에서
    /// 숨긴 상태는 세로를 거쳐도 유지된다. 가로도 좁은 iPhone(iPhone 17 등)에는 가로에서도 없다.
    func testRotatingAnIPhoneShowsTheAppSidebarOnlyWhereItFits() throws {
        try XCTSkipIf(UIDevice.current.userInterfaceIdiom == .pad, "iPhone 전용")
        try XCTSkipIf(XCUIDevice.shared.hinge != nil, "폴더블은 testFoldingTheInnerDisplay")
        launch()
        turnOnAppSidebar()
        assertNoAppSidebar("세로")
        XCUIDevice.shared.orientation = .landscapeLeft
        pause(2.5)
        report("landscape")
        let wide = windowFrame.width >= 900
        let title = element("보관함")
        log("CHECK landscape width=\(windowFrame.width) wide=\(wide) title=\(title.exists ? title.frame : .zero)")
        guard wide else {
            assertNoAppSidebar("가로(좁은 화면)")
            return
        }
        expectText("보관함", "가로의 옆 열")
        XCTAssertFalse(barButton("보관함 선택").exists, "옆 열이 있으면 메뉴 버튼 없음")
        XCTAssertLessThan(element("보관함").frame.minX, 300, "왼쪽 열")
        expectText("사이드바: 보임", "처음부터 보이는 상태(initiallyVisible)")
        assertClearOfAppSidebar("landscape")
        barButton("사이드바 숨기기").tap()
        pause(1.5)
        expectText("사이드바: 숨김", "앱 버튼으로 숨김")

        XCUIDevice.shared.orientation = .portrait
        pause(2.5)
        report("portrait again")
        assertNoAppSidebar("세로로 돌아옴")
        XCUIDevice.shared.orientation = .landscapeLeft
        pause(2.5)
        report("landscape again")
        expectText("사이드바: 숨김", "가로에서 숨긴 상태 유지")
        XCTAssertFalse(element("보관함").exists, "숨긴 옆 열")
        barButton("사이드바 보기").tap()
        pause(1.5)
        expectText("보관함", "다시 보임")
        expectText("사이드바: 보임", "보이는 상태")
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
        XCTAssertFalse(barButton("보관함 선택").exists, "옆 열이 있으면 메뉴 버튼 없음")
        expectText("사이드바: 보임", "보이는 상태")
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
        expectText("사이드바: 숨김", "앱 버튼으로 숨김")
        barButton("사이드바 보기").tap()
        pause(1.5)
        expectText("사이드바: 보임", "앱 버튼으로 보임")

        let systemHide = app.buttons.matching(NSPredicate(format: "label IN %@", ["Hide Sidebar", "사이드바 가리기"])).firstMatch
        XCTAssertTrue(systemHide.waitForExistence(timeout: 3), "UIKit의 숨기기 버튼")
        systemHide.tap()
        pause(1.5)
        report("hidden by UIKit")
        expectText("사이드바: 숨김", "UIKit 버튼으로 숨기면 상태가 따라옴")
        XCUIDevice.shared.orientation = .portrait
        pause(2)
        report("portrait")
        expectText("사이드바: 숨김", "회전해도 숨김 유지")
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
