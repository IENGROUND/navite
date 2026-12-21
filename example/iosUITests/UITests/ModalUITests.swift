import XCTest

/// Settings 탭의 메모 시트(medium·large)와 소개 전체 화면 커버.
final class ModalUITests: ExampleAppTestCase {
    private var sheetBar: XCUIElement { app.navigationBars["새 메모"] }

    private func openNote() {
        launch()
        app.tabBars.buttons["Settings"].tap()
        tap("메모 작성")
        XCTAssertTrue(sheetBar.waitForExistence(timeout: 5), "메모 시트")
        pause(1)
    }

    /// 시트의 내비게이션 바를 잡고 세로로 끈다.
    private func dragSheet(by dy: CGFloat, velocity: CGFloat, hold: Double) {
        let start = sheetBar.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5))
        start.press(forDuration: 0.05, thenDragTo: start.withOffset(CGVector(dx: 0, dy: dy)),
                    withVelocity: XCUIGestureVelocity(velocity), thenHoldForDuration: hold)
        pause(1)
    }

    private var screenHeight: CGFloat { app.frame.height }

    func testSwipingTheSheetDownPopsItAndACancelledSwipeKeepsIt() {
        openNote()
        log("CHECK sheet top \(sheetBar.frame.minY) of \(screenHeight)")
        XCTAssertGreaterThan(sheetBar.frame.minY, screenHeight * 0.3, "medium detent로 열림")
        tap("도장 찍기")
        expectText("도장 1개", "시트 안 상태")

        dragSheet(by: 60, velocity: 80, hold: 0.4)
        XCTAssertTrue(sheetBar.exists, "취소한 스와이프는 시트를 유지")
        expectText("도장 1개", "취소 후 상태 유지")

        dragSheet(by: 500, velocity: 1500, hold: 0)
        XCTAssertFalse(sheetBar.waitForExistence(timeout: 2), "스와이프로 닫힘")
        expectText("메모 작성", "Settings로 돌아옴")

        tap("메모 작성")
        XCTAssertTrue(sheetBar.waitForExistence(timeout: 5))
        expectText("도장 0개", "닫힌 시트의 엔트리는 pop되어 상태가 초기화됨")
    }

    func testTheSheetGrowsToLargeAndItsListScrolls() {
        openNote()
        dragSheet(by: -400, velocity: 600, hold: 0.2)
        log("CHECK sheet top after drag \(sheetBar.frame.minY)")
        XCTAssertLessThan(sheetBar.frame.minY, screenHeight * 0.2, "large detent")
        let row = element("메모 줄 3")
        XCTAssertTrue(row.waitForExistence(timeout: 5))
        for _ in 0..<4 {
            let start = row.exists ? row.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5))
                : at(app.frame.width / 2, screenHeight * 0.7)
            start.press(forDuration: 0.05, thenDragTo: start.withOffset(CGVector(dx: 0, dy: -350)),
                        withVelocity: XCUIGestureVelocity(1200), thenHoldForDuration: 0)
            pause(0.5)
        }
        XCTAssertTrue(element("메모 줄 30").isHittable, "시트 안 목록 스크롤")
        XCTAssertTrue(sheetBar.exists, "스크롤은 시트를 닫지 않음")
    }

    func testPushingInsideTheSheetAndSwipingBackFromItsEdge() {
        openNote()
        dragSheet(by: -400, velocity: 600, hold: 0.2)
        tap("받는 사람: 민지")
        XCTAssertTrue(app.navigationBars["받는 사람"].waitForExistence(timeout: 5), "시트 안에서 push")
        XCTAssertFalse(sheetBar.exists)

        let start = at(2, screenHeight * 0.5)
        start.press(forDuration: 0.05, thenDragTo: start.withOffset(CGVector(dx: 320, dy: 0)),
                    withVelocity: XCUIGestureVelocity(1200), thenHoldForDuration: 0)
        XCTAssertTrue(sheetBar.waitForExistence(timeout: 5), "가장자리 스와이프로 시트 루트에 돌아옴")
        expectText("받는 사람: 민지", "시트 루트")

        tap("받는 사람: 민지")
        tap("서준")
        expectText("받는 사람: 서준", "선택 후 pop")
        XCTAssertTrue(sheetBar.exists)
    }

    func testABackHandlerHoldsTheSheetWhileTyping() {
        openNote()
        dragSheet(by: -400, velocity: 600, hold: 0.2)
        // Compose 텍스트 필드는 XCUITest의 textFields로 드러나지 않는다. 시트 바 바로 아래의 필드를 누른다.
        let fieldY = sheetBar.frame.maxY + 45
        at(app.frame.width / 2, fieldY).tap()
        let keyboard = app.keyboards.firstMatch
        XCTAssertTrue(keyboard.waitForExistence(timeout: 5), "키보드")
        app.typeText("hello")
        pause(1)
        log("CHECK field y \(fieldY) keyboard \(keyboard.frame)")
        XCTAssertLessThan(fieldY, keyboard.frame.minY, "키보드가 시트 안 텍스트 필드를 가리지 않음")

        // 입력한 값은 접근성 식별자로 드러나지 않는다. 입력이 있어야 켜지는 핸들러로 확인한다.
        dragSheet(by: 500, velocity: 1500, hold: 0)
        XCTAssertTrue(sheetBar.exists, "작성 중에는 스와이프로 닫히지 않음")
        expectText("작성 중인 메모를 버릴까요?", "핸들러가 뒤로가기를 받음")
        tap("버리기")
        XCTAssertFalse(sheetBar.waitForExistence(timeout: 2), "앱이 엔트리를 빼서 닫음")
        expectText("메모 작성", "Settings로 돌아옴")
    }

    /// 시트 안 툴바: 화면 상태를 따르는 활성 상태, 버튼 동작, push한 화면에서 숨김과 돌아왔을 때 표시.
    func testTheSheetToolbarFollowsTheNoteAndHidesOnPush() {
        openNote()
        let removeStamp = app.toolbars.buttons["도장 빼기"]
        XCTAssertTrue(removeStamp.waitForExistence(timeout: 5), "시트 안 툴바")
        // iOS 26 이상의 툴바 요소는 떠 있는 버튼을 담는 큰 영역으로 잡히므로 버튼 위치로 확인한다.
        log("CHECK toolbar button \(removeStamp.frame) sheet bar \(sheetBar.frame) screen \(screenHeight)")
        XCTAssertGreaterThan(removeStamp.frame.minY, sheetBar.frame.maxY + screenHeight * 0.2, "툴바는 시트 아래쪽")
        XCTAssertLessThanOrEqual(removeStamp.frame.maxY, screenHeight, "medium 시트에서 툴바가 화면 안에 있음")
        XCTAssertFalse(removeStamp.isEnabled, "도장이 없으면 비활성")
        XCTAssertFalse(app.toolbars.buttons["메모 지우기"].isEnabled, "메모가 비어 있으면 비활성")

        tap("도장 찍기")
        expectText("도장 1개", "목록 버튼으로 도장 추가")
        expectEnabled(removeStamp, true, "도장이 생기면 활성")
        removeStamp.tap()
        expectText("도장 0개", "툴바 버튼 동작")
        expectEnabled(removeStamp, false, "도장이 없어지면 다시 비활성")

        app.toolbars.buttons["받는 사람 선택"].tap()
        let recipientBar = app.navigationBars["받는 사람"]
        XCTAssertTrue(recipientBar.waitForExistence(timeout: 5), "툴바 버튼으로 시트 안 push")
        XCTAssertTrue(waitUntil(removeStamp, "exists == false"), "툴바가 없는 화면에서는 툴바를 숨김")

        recipientBar.buttons.element(boundBy: 0).tap()
        XCTAssertTrue(sheetBar.waitForExistence(timeout: 5), "뒤로 버튼으로 시트 루트에 돌아옴")
        XCTAssertTrue(removeStamp.waitForExistence(timeout: 5), "돌아오면 툴바가 다시 보임")
    }

    private func waitUntil(_ element: XCUIElement, _ format: String, timeout: TimeInterval = 5) -> Bool {
        let expectation = XCTNSPredicateExpectation(predicate: NSPredicate(format: format), object: element)
        return XCTWaiter().wait(for: [expectation], timeout: timeout) == .completed
    }

    private func expectEnabled(_ element: XCUIElement, _ enabled: Bool, _ phase: String,
                               file: StaticString = #filePath, line: UInt = #line) {
        let ok = waitUntil(element, "isEnabled == \(enabled ? "true" : "false")")
        log("CHECK \(phase): enabled=\(element.isEnabled)")
        XCTAssertTrue(ok, phase, file: file, line: line)
    }

    func testTheFullScreenCoverStaysUntilItsCloseButton() {
        launch()
        app.tabBars.buttons["Settings"].tap()
        tap("소개 보기")
        let cover = app.navigationBars["소개"]
        XCTAssertTrue(cover.waitForExistence(timeout: 5), "전체 화면 커버")
        pause(1)
        log("CHECK cover top \(cover.frame.minY)")

        let start = cover.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5))
        start.press(forDuration: 0.05, thenDragTo: start.withOffset(CGVector(dx: 0, dy: 500)),
                    withVelocity: XCUIGestureVelocity(1500), thenHoldForDuration: 0)
        pause(1)
        XCTAssertTrue(cover.exists, "커버는 스와이프로 닫히지 않음")

        tap("커버 안에서 상세 열기")
        expectText("Selected item: 7", "커버 안에서 push")
        XCTAssertTrue(element("메모 추가").waitForExistence(timeout: 5), "커버 안 화면의 FAB")
        tapBack()
        XCTAssertTrue(cover.waitForExistence(timeout: 5), "커버 루트로 돌아옴")

        cover.buttons["닫기"].tap()
        XCTAssertFalse(cover.waitForExistence(timeout: 2), "닫기 버튼으로 닫힘")
        expectText("소개 보기", "Settings로 돌아옴")
    }
}
