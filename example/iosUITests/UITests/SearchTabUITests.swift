import XCTest

final class SearchTabUITests: ExampleAppTestCase {
    /// iOS 27 이상에서 강조된 검색 탭은 탭 묶음 밖의 버튼이다.
    private func searchTab() -> XCUIElement {
        let inTabBar = app.tabBars.buttons["Search"]
        return inTabBar.exists ? inTabBar : app.buttons["Search"].firstMatch
    }

    func testSearchFiltersPushesAndKeepsItsQuery() {
        launch()
        searchTab().tap()
        let field = app.searchFields.firstMatch
        XCTAssertTrue(field.waitForExistence(timeout: 5), "검색 필드")
        field.tap()
        field.typeText("Result 4")
        expectText("Result 41", "검색 결과")
        XCTAssertFalse(element("Result 3").exists, "검색어와 맞지 않는 결과")
        tap("Result 41")
        expectText("Selected item: 41", "검색 결과 상세")
        tapBack()
        expectText("Result 41", "검색 결과로 돌아옴")
        XCTAssertEqual(app.searchFields.firstMatch.value as? String, "Result 4", "검색어 유지")
    }
}
