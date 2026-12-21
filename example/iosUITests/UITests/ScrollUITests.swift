import XCTest

final class ScrollUITests: ExampleAppTestCase {
    func testPullToRefreshUpdatesSettingsBadge() {
        launch()
        at(200, 310).press(forDuration: 0.05, thenDragTo: at(200, 650), withVelocity: 600, thenHoldForDuration: 0)
        pause(2)
        app.tabBars.buttons["Settings"].tap()
        expectText("새 업데이트 1건", "당겨서 새로고침 완료")
        expectText("확인할 업데이트 1건", "네이티브 바 텍스트 갱신")
        tap("업데이트 모두 확인")
        expectText("새 업데이트 0건", "업데이트 확인 완료")
    }

    func testTabSwitchKeepsScroll() {
        launch()
        at(200, 700).press(forDuration: 0.05, thenDragTo: at(200, 250), withVelocity: 600, thenHoldForDuration: 0.3)
        pause(1)
        // iOS 26 이상의 예제는 아래로 스크롤하면 탭 바를 줄인다(OnScrollDown). 줄어든 탭 바에는
        // 선택한 탭만 있으므로 위로 스크롤해 펼친다. 짧고 느린 스크롤로는 펼쳐지지 않는다(UIKit 동작).
        // 스크롤 위치는 그 뒤에 잰다.
        if !app.tabBars.buttons["Settings"].exists {
            at(200, 300).press(forDuration: 0.05, thenDragTo: at(200, 750), withVelocity: 600, thenHoldForDuration: 0.3)
            pause(1)
        }
        let row = element("Row 12")
        XCTAssertTrue(row.waitForExistence(timeout: 3))
        let before = row.frame
        app.tabBars.buttons["Settings"].tap()
        app.tabBars.buttons["Home"].tap(); pause(1)
        XCTAssertTrue(row.exists)
        XCTAssertEqual(before.minY, row.frame.minY, accuracy: 1)
    }

    func testLandscape() {
        launch()
        XCUIDevice.shared.orientation = .landscapeLeft; pause(1)
        tap("Row 2")
        expectText("Selected item: 2", "가로 화면 상세")
        tapBack()
        expectText("Row 2", "가로 화면 루트")
    }
}
