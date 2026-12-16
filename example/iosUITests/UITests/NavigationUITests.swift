import XCTest

final class NavigationUITests: ExampleAppTestCase {
    private let hiddenTabBarRow = "Row 4 · iOS 하단 탭 바 숨김"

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
        tap("Row 5")
        expectText("Selected item: 5", "새 상세")
        tapBack()
        expectText("Row 5", "한 번 뒤로 가면 루트")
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
