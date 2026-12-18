import XCTest

final class NavigationUITests: ExampleAppTestCase {
    private let hiddenTabBarRow = "Row 4 · iOS 하단 탭 바 숨김"
    private let toolbarRow = "Row 5 · 하단 툴바"

    func testProfileTabSelectedAndUnselected() {
        launch()
        let myTab = app.tabBars.buttons["MY"]
        let homeTab = app.tabBars.buttons["Home"]
        XCTAssertTrue(myTab.waitForExistence(timeout: 5))
        XCTAssertFalse(myTab.isSelected)

        myTab.tap()
        expectText("예제 프로필", "MY 탭 선택")
        XCTAssertTrue(myTab.isSelected)
        let selected = XCTAttachment(screenshot: myTab.screenshot())
        selected.name = "MY-selected"
        selected.lifetime = .keepAlways
        add(selected)

        homeTab.tap()
        expectText(hiddenTabBarRow, "Home 탭 복귀")
        XCTAssertFalse(myTab.isSelected)
        let unselected = XCTAttachment(screenshot: myTab.screenshot())
        unselected.name = "MY-unselected"
        unselected.lifetime = .keepAlways
        add(unselected)
    }

    func testPushAndNativeBack() {
        launch()
        let homeTab = app.tabBars.buttons["Home"]
        XCTAssertTrue(homeTab.isHittable)
        tap(hiddenTabBarRow)
        expectText("Selected item: 4", "상세 화면")
        XCTAssertTrue(app.navigationBars["Detail 4"].exists)
        XCTAssertFalse(homeTab.isHittable)
        tapBack()
        expectText(hiddenTabBarRow, "뒤로가기")
        XCTAssertTrue(app.navigationBars["Home"].exists)
        expectTabBarToReturn(homeTab)
    }

    func testCancelledAndCompletedSwipe() {
        launch()
        let homeTab = app.tabBars.buttons["Home"]
        tap(hiddenTabBarRow); pause(1)
        XCTAssertFalse(homeTab.isHittable)
        edgeSwipe(distance: 50, velocity: 80, hold: 0.3); pause(1)
        expectText("Selected item: 4", "스와이프 취소")
        XCTAssertFalse(homeTab.isHittable)
        edgeSwipe(distance: 320, velocity: 1200, hold: 0); pause(1)
        expectText(hiddenTabBarRow, "스와이프 완료")
        expectTabBarToReturn(homeTab)
    }

    /// 처음 선택되지 않은 탭도 큰 제목으로 시작한다. iOS 18은 화면에 나오기 전에 로드된 내비게이션 뷰의 바를 인라인으로 배치한다.
    func testTabsSelectedLaterStartWithLargeTitles() {
        launch()
        app.tabBars.buttons["Settings"].tap()
        let settings = app.navigationBars["Settings"]
        XCTAssertTrue(settings.waitForExistence(timeout: 5))
        log("CHECK Settings bar height \(settings.frame.height)")
        XCTAssertGreaterThan(settings.frame.height, 70, "Settings 큰 제목")
        let searchTab = app.tabBars.buttons["Search"].exists ? app.tabBars.buttons["Search"] : app.buttons["Search"].firstMatch
        searchTab.tap()
        let search = app.navigationBars["Search"]
        XCTAssertTrue(search.waitForExistence(timeout: 5))
        log("CHECK Search bar height \(search.frame.height)")
        XCTAssertGreaterThan(search.frame.height, 70, "Search 큰 제목")
        XCTAssertTrue(app.searchFields.firstMatch.exists, "검색 필드")
    }

    /// 선택된 탭을 다시 누르면 UIKit이 루트로 pop하고, Kotlin 백스택도 루트로 줄어든다.
    func testRetappingTheSelectedTabPopsToRoot() {
        launch()
        tap("Row 3")
        expectText("Selected item: 3", "상세")
        app.tabBars.buttons["Home"].tap()
        expectText("Row 3", "탭을 다시 눌러 루트")
        tap(toolbarRow)
        expectText("Selected item: 5", "새 상세")
        tapBack()
        expectText(toolbarRow, "한 번 뒤로 가면 루트")
        XCTAssertFalse(element("Selected item: 3").exists, "이전 상세가 남지 않음")
    }

    private func expectTabBarToReturn(_ tab: XCUIElement, file: StaticString = #filePath, line: UInt = #line) {
        let visible = XCTNSPredicateExpectation(predicate: NSPredicate(format: "hittable == true"), object: tab)
        XCTAssertEqual(XCTWaiter.wait(for: [visible], timeout: 5), .completed, file: file, line: line)
    }

    func testTabsKeepTheirBackStacks() {
        launch()
        tap("Row 3")
        app.tabBars.buttons["Settings"].tap()
        tap("Open detail")
        expectText("Selected item: 42", "설정 상세")
        app.tabBars.buttons["Home"].tap()
        expectText("Selected item: 3", "홈 스택 유지")
        tapBack()
        expectText("Row 3", "홈 루트")
        app.tabBars.buttons["Settings"].tap()
        expectText("Selected item: 42", "설정 스택 유지")
        tapBack()
        expectText("Open detail", "설정 루트")
    }

    func testDetailBarAndFloatingAction() {
        launch()
        tap("Row 3")
        let favorite = app.navigationBars.buttons["즐겨찾기 전환"]
        XCTAssertTrue(favorite.waitForExistence(timeout: 5))
        XCTAssertTrue(favorite.isEnabled)
        favorite.tap()
        expectText("즐겨찾기에 추가됨", "전환 후 바 버튼 실행")
        tap("메모 추가")
        expectText("메모 수 1개", "네이티브 FAB 실행")
        expectText("메모 1개", "네이티브 바 라벨 갱신")
    }

    /// 탭 안 상세 화면의 툴바: 탭 바와 미니 플레이어를 숨긴 자리에 놓이고, 상태를 따르며, 스와이프 취소에는 남고 pop하면 숨겨진다.
    func testDetailToolbarBackgroundCanBeChangedInPlace() {
        launch()
        tap(toolbarRow)
        expectText("Selected item: 5", "툴바가 있는 상세")
        let joined = element("붙이기")
        let separate = element("분리하기")
        guard ProcessInfo.processInfo.operatingSystemVersion.majorVersion >= 26 else {
            XCTAssertFalse(joined.exists)
            XCTAssertFalse(separate.exists)
            return
        }

        expectText("하단 툴바 배경", "툴바 배경 선택")
        tap("메모 추가")
        XCTAssertTrue(waitUntil(joined, "selected == true"))
        pause(1)
        tap("분리하기")
        XCTAssertTrue(waitUntil(separate, "selected == true"))
        log("툴바 배경 분리")
        pause(1)
        app.toolbars.buttons["메모 빼기"].tap()
        expectText("메모 수 0개", "분리된 툴바 버튼 동작")

        tap("붙이기")
        XCTAssertTrue(waitUntil(joined, "selected == true"))
        log("툴바 배경 연결")
        pause(1)
    }

    func testDetailToolbarFollowsTheScreenAndHidesOnPop() {
        launch()
        let homeTab = app.tabBars.buttons["Home"]
        tap(toolbarRow)
        expectText("Selected item: 5", "툴바가 있는 상세")
        let removeNote = app.toolbars.buttons["메모 빼기"]
        let clearNotes = app.toolbars.buttons["메모 비우기"]
        XCTAssertTrue(removeNote.waitForExistence(timeout: 5), "상세 화면의 툴바")
        XCTAssertFalse(removeNote.isEnabled, "메모가 없으면 비활성")
        XCTAssertFalse(clearNotes.isEnabled)
        pause(1)

        let fab = element("메모 추가")
        log("CHECK toolbar \(removeNote.frame) fab \(fab.frame) window \(app.windows.firstMatch.frame)")
        XCTAssertFalse(homeTab.isHittable, "툴바가 있는 화면은 탭 바를 숨김")
        XCTAssertFalse(element("재생").exists, "툴바가 있는 화면에는 미니 플레이어가 없음")
        XCTAssertLessThanOrEqual(fab.frame.maxY, removeNote.frame.minY, "FAB는 툴바 위")
        XCTAssertGreaterThan(fab.frame.minY, app.windows.firstMatch.frame.height * 0.6, "FAB는 화면 아래쪽")

        tap("메모 추가")
        expectText("메모 수 1개", "FAB로 메모 추가")
        XCTAssertTrue(waitUntil(removeNote, "isEnabled == true"), "메모가 생기면 활성")
        removeNote.tap()
        expectText("메모 수 0개", "툴바 버튼 동작")
        tap("메모 추가")
        tap("메모 추가")
        expectText("메모 수 2개", "메모 두 개")
        clearNotes.tap()
        expectText("메모 수 0개", "툴바로 모두 비움")

        edgeSwipe(distance: 50, velocity: 80, hold: 0.3); pause(1)
        expectText("Selected item: 5", "스와이프 취소")
        XCTAssertTrue(removeNote.waitForExistence(timeout: 3), "스와이프를 취소하면 툴바 유지")
        XCTAssertTrue(waitUntil(element("재생"), "exists == false"), "스와이프를 취소하면 미니 플레이어도 다시 빠짐")

        tapBack()
        expectText(toolbarRow, "뒤로가기")
        XCTAssertTrue(waitUntil(removeNote, "exists == false"), "툴바가 없는 화면으로 돌아오면 숨김")
        XCTAssertTrue(waitUntil(homeTab, "hittable == true"), "탭 바 복귀")
        if ProcessInfo.processInfo.operatingSystemVersion.majorVersion >= 26 {
            XCTAssertTrue(element("재생").waitForExistence(timeout: 3), "미니 플레이어 복귀")
            // 미니 플레이어가 pop 시작에 돌아오므로, 탭 바는 처음부터 미니 플레이어 폭에 맞춰 나온다.
            let player = element("재생")
            log("CHECK home tab \(homeTab.frame) player \(player.frame)")
            XCTAssertGreaterThan(homeTab.frame.width, app.windows.firstMatch.frame.width * 0.3, "탭 묶음이 미니 플레이어 폭으로 늘어남")
        }
        tap("Row 3")
        expectText("Selected item: 3", "툴바가 없는 상세")
        pause(1)
        XCTAssertFalse(removeNote.exists, "다른 상세에는 툴바가 없음")
    }

    func testTheHomeBarButtonTurnsTheMiniPlayerOffAndOn() {
        launch()
        let homeTab = app.tabBars.buttons["Home"]
        let isIOS26 = ProcessInfo.processInfo.operatingSystemVersion.majorVersion >= 26
        let width = app.windows.firstMatch.frame.width

        let turnOff = app.navigationBars.buttons["미니 플레이어 끄기"]
        XCTAssertTrue(turnOff.waitForExistence(timeout: 5), "Home 오른쪽 버튼")
        if isIOS26 {
            XCTAssertTrue(element("재생").waitForExistence(timeout: 3), "처음에는 미니 플레이어가 있음")
            log("CHECK start: home tab \(homeTab.frame)")
            XCTAssertGreaterThan(homeTab.frame.width, width * 0.3, "탭 묶음이 미니 플레이어 폭으로 늘어남")
        }
        turnOff.tap()
        XCTAssertTrue(app.navigationBars.buttons["미니 플레이어 켜기"].waitForExistence(timeout: 3), "끄면 켜기 버튼")
        XCTAssertTrue(waitUntil(element("재생"), "exists == false"), "끄면 미니 플레이어가 바로 빠짐")
        if isIOS26 {
            pause(1)
            log("CHECK off: home tab \(homeTab.frame)")
            XCTAssertLessThan(homeTab.frame.width, width * 0.3, "미니 플레이어가 없으면 탭 묶음이 탭 내용 폭으로 줄어듦")
        }
        app.tabBars.buttons["Settings"].tap()
        expectText("미리보기 열기", "Settings 화면")
        pause(1)
        XCTAssertFalse(element("재생").exists, "Settings에도 미니 플레이어 없음(iOS 18은 대체 UI)")

        homeTab.tap()
        let turnOn = app.navigationBars.buttons["미니 플레이어 켜기"]
        XCTAssertTrue(turnOn.waitForExistence(timeout: 5), "꺼져 있으면 켜기 버튼")
        turnOn.tap()
        XCTAssertTrue(app.navigationBars.buttons["미니 플레이어 끄기"].waitForExistence(timeout: 3), "켜면 끄기 버튼")
        if isIOS26 {
            XCTAssertTrue(element("재생").waitForExistence(timeout: 3), "켜면 미니 플레이어가 바로 붙음")
            pause(1)
            log("CHECK on: home tab \(homeTab.frame)")
            XCTAssertGreaterThan(homeTab.frame.width, width * 0.3, "탭 묶음이 다시 늘어남")
        }
        app.tabBars.buttons["Settings"].tap()
        expectText("미리보기 열기", "Settings 화면")
        XCTAssertTrue(element("재생").waitForExistence(timeout: 3), "Settings에서도 미니 플레이어가 보임")
    }

    func testTheHomeBarButtonConnectsAndSeparatesTheSearchTab() throws {
        try XCTSkipUnless(ProcessInfo.processInfo.operatingSystemVersion.majorVersion >= 27, "prominentTab은 iOS 27 이상")
        launch()
        let homeTab = app.tabBars.buttons["Home"]
        let searchTab = app.tabBars.buttons["Search"].exists ? app.tabBars.buttons["Search"] : app.buttons["Search"].firstMatch
        XCTAssertTrue(homeTab.waitForExistence(timeout: 5))
        pause(1)
        log("CHECK separated: home \(homeTab.frame) search \(searchTab.frame)")
        XCTAssertLessThan(searchTab.frame.width, 80, "처음에는 검색 탭이 원형 버튼")

        let connect = app.navigationBars.buttons["검색 탭 연결"]
        XCTAssertTrue(connect.waitForExistence(timeout: 5), "Home 오른쪽 버튼")
        connect.tap()
        XCTAssertTrue(app.navigationBars.buttons["검색 탭 분리"].waitForExistence(timeout: 3), "연결하면 분리 버튼")
        pause(1)
        log("CHECK connected: home \(homeTab.frame) search \(searchTab.frame)")
        XCTAssertEqual(searchTab.frame.width, homeTab.frame.width, accuracy: 1, "검색 탭이 다른 탭과 같은 폭으로 한 묶음에 들어감")
        XCTAssertEqual(searchTab.frame.minY, homeTab.frame.minY, accuracy: 1)

        searchTab.tap()
        XCTAssertTrue(app.navigationBars["Search"].waitForExistence(timeout: 5), "연결된 검색 탭 선택")
        homeTab.tap()
        let separate = app.navigationBars.buttons["검색 탭 분리"]
        XCTAssertTrue(separate.waitForExistence(timeout: 5))
        separate.tap()
        XCTAssertTrue(app.navigationBars.buttons["검색 탭 연결"].waitForExistence(timeout: 3), "분리하면 연결 버튼")
        pause(1)
        log("CHECK separated again: home \(homeTab.frame) search \(searchTab.frame)")
        XCTAssertLessThan(searchTab.frame.width, 80, "다시 원형 버튼")
    }

    private func waitUntil(_ element: XCUIElement, _ format: String, timeout: TimeInterval = 5) -> Bool {
        let expectation = XCTNSPredicateExpectation(predicate: NSPredicate(format: format), object: element)
        return XCTWaiter().wait(for: [expectation], timeout: timeout) == .completed
    }

    func testPreviewHidesAndRestoresNavigationBar() {
        launch()
        app.tabBars.buttons["Settings"].tap()
        tap("미리보기 열기")
        expectText("항목 42 미리보기", "미리보기 화면")
        let bar = app.navigationBars["미리보기"]
        XCTAssertFalse(bar.exists && bar.isHittable)
        tap("미리보기 닫기")
        XCTAssertTrue(app.navigationBars["Settings"].waitForExistence(timeout: 5))
    }
}
