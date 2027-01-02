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

    /// `Modifier.nativeScrollExclusion()`을 붙인 서명란에서 시작한 드래그는 화면을 스크롤하지 않고 서명란에 끝까지 전달된다.
    func testDraggingInAnExcludedAreaDoesNotScrollThePage() {
        launch()
        app.buttons["Settings"].firstMatch.tap()
        tap("서명하기")
        let pad = element("서명란")
        XCTAssertTrue(pad.waitForExistence(timeout: 5))
        pause(1)
        let restingTop = pad.frame.minY
        /// 화면이 움직인 거리.
        func drag(from y: CGFloat) -> CGFloat {
            let before = pad.frame.minY
            at(200, y).press(forDuration: 0.05, thenDragTo: at(200, y - 70), withVelocity: 300, thenHoldForDuration: 0.5)
            pause(1)
            return pad.frame.minY - before
        }
        func checkExcluded(_ phase: String) {
            XCTAssertEqual(drag(from: pad.frame.midY), 0, accuracy: 1, "\(phase): 화면 고정")
            XCTAssertTrue(element("마지막 획 높이 70").exists, "\(phase): 서명란이 드래그를 끝까지 받음")
        }
        checkExcluded("처음")
        XCTAssertEqual(drag(from: pad.frame.minY + 3), 0, accuracy: 1, "서명란 위쪽 경계를 넘어도 화면 고정")
        XCTAssertTrue(element("마지막 획 높이 70").exists, "서명란에서 시작한 획은 경계 밖까지 전달됨")
        XCTAssertLessThan(drag(from: pad.frame.maxY + 150), -30, "서명란 밖에서는 스크롤")
        checkExcluded("스크롤한 뒤")

        func returnToTop() {
            let margin = pad.frame.minX / 2
            at(margin, 300).press(forDuration: 0.05, thenDragTo: at(margin, 700), withVelocity: 600, thenHoldForDuration: 0.3)
            let atTop = XCTNSPredicateExpectation(predicate: NSPredicate { _, _ in abs(pad.frame.minY - restingTop) < 1 }, object: nil)
            XCTAssertEqual(XCTWaiter.wait(for: [atTop], timeout: 5), .completed, "서명란이 처음 위치로 돌아옴")
        }
        returnToTop()
        XCTAssertLessThan(drag(from: pad.frame.maxY + 3), -30, "서명란 아래쪽 경계 밖에서 시작하면 스크롤")

        // 붙이지 않으면 같은 드래그가 화면을 스크롤한다.
        returnToTop()
        tap("스크롤 제외")
        pause(0.5)
        XCTAssertLessThan(drag(from: pad.frame.midY), -30, "제외하지 않으면 스크롤")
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
