import UIKit
import XCTest

/// Settings 탭의 채팅 화면: 역방향 메시지 목록 아래에 고정한 입력창과 키보드.
final class ChatUITests: ExampleAppTestCase {
    private var chatBar: XCUIElement { app.navigationBars["채팅"] }
    private var sendButton: XCUIElement { element("보내기") }
    private var keyboard: XCUIElement { app.keyboards.firstMatch }

    private func openChat() {
        launch()
        let settingsTab = app.tabBars.buttons["Settings"].firstMatch
        (settingsTab.exists ? settingsTab : app.buttons["Settings"].firstMatch).tap()
        tap("채팅 열기")
        XCTAssertTrue(chatBar.waitForExistence(timeout: 5), "채팅 화면")
        XCTAssertTrue(sendButton.waitForExistence(timeout: 5), "입력창")
        pause(1)
    }

    /// 키보드까지 담은 화면. simctl 스크린샷(iOS 27)에는 키보드가 찍히지 않는다.
    private func attachScreenshot(_ name: String) {
        let attachment = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        attachment.name = name
        attachment.lifetime = .keepAlways
        add(attachment)
    }

    /// 입력창의 텍스트 필드를 누른다. Compose 텍스트 필드는 `textFields`로 드러나지 않아 보내기 버튼 왼쪽을 누른다.
    private func focusField() {
        let send = sendButton.frame
        at(send.minX - 80, send.midY).tap()
        XCTAssertTrue(keyboard.waitForExistence(timeout: 5), "키보드")
        pause(1.5)
    }

    /// 목록을 세로로 끈다. 양수면 아래로 끌어 이전 메시지를 본다. 키보드까지 끌면 키보드가 내려가므로 그 위에서 멈춘다.
    private func dragList(by dy: CGFloat) {
        let start = at(app.frame.width / 2, dy > 0 ? chatBar.frame.maxY + 60 : sendButton.frame.minY - 60)
        start.press(forDuration: 0.05, thenDragTo: start.withOffset(CGVector(dx: 0, dy: dy)),
                    withVelocity: XCUIGestureVelocity(2500), thenHoldForDuration: 0)
    }

    /// 입력창은 홈 인디케이터 위에서 시작하고, 키보드가 올라오면 키보드 바로 위로 올라간다.
    /// 내비게이션 바와 목록의 최신 메시지는 제자리에 남는다(포커스 이동이 겹치지 않음).
    /// 목록을 누르면 키보드가 내려가고 입력창이 처음 자리로 돌아온다.
    func testTheComposerRidesOnTheKeyboard() {
        openChat()
        XCTAssertFalse(app.tabBars.buttons["Settings"].isHittable, "탭 바 숨김")
        let screen = app.frame
        let barBefore = chatBar.frame
        let sendBefore = sendButton.frame
        log("CHECK before: send \(sendBefore) bar \(barBefore) screen \(screen)")
        XCTAssertLessThan(sendBefore.maxY, screen.maxY - 30, "입력창이 홈 인디케이터 위")
        expectText("받은 메시지 30", "최신 메시지")
        XCTAssertLessThan(element("받은 메시지 30").frame.maxY, sendBefore.minY, "최신 메시지가 입력창 위")

        focusField()
        let sendAfter = sendButton.frame
        let keyboardFrame = keyboard.frame
        let newestAfter = element("받은 메시지 30").frame
        attachScreenshot("focused")
        log("CHECK focused: send \(sendAfter) keyboard \(keyboardFrame) bar \(chatBar.frame) newest \(newestAfter)")
        XCTAssertLessThanOrEqual(sendAfter.maxY, keyboardFrame.minY + 1, "입력창이 키보드 위")
        // 키보드 요소는 위쪽 제안 막대(27.3에서 44pt)를 빼고 잡힌다. 포커스 이동이 겹치면 키보드 높이만큼 더 벌어진다.
        XCTAssertLessThan(keyboardFrame.minY - sendAfter.maxY, 70, "입력창이 키보드 바로 위(이동이 겹치지 않음)")
        XCTAssertEqual(chatBar.frame.minY, barBefore.minY, accuracy: 1, "내비게이션 바 제자리")
        XCTAssertLessThan(newestAfter.maxY, sendAfter.minY, "최신 메시지가 입력창 위")
        XCTAssertGreaterThan(newestAfter.minY, chatBar.frame.maxY, "최신 메시지가 내비게이션 바 아래")

        at(screen.width / 2, chatBar.frame.maxY + 120).tap()
        XCTAssertTrue(keyboard.waitForNonExistence(timeout: 5), "목록을 누르면 키보드가 내려감")
        pause(1)
        let sendDismissed = sendButton.frame
        let newestDismissed = element("받은 메시지 30").frame
        attachScreenshot("dismissed")
        log("CHECK dismissed: send \(sendDismissed) newest \(newestDismissed)")
        XCTAssertEqual(sendDismissed.maxY, sendBefore.maxY, accuracy: 1, "입력창이 처음 자리로 돌아옴")
        XCTAssertLessThan(newestDismissed.maxY, sendDismissed.minY, "최신 메시지가 입력창 위")
        XCTAssertGreaterThan(newestDismissed.maxY, sendDismissed.minY - 40, "목록이 밀리지 않고 최신 메시지가 입력창 바로 위")
    }

    func testTheComposerStaysAtTheBottomWithAFloatingKeyboard() throws {
        let simulatorModel = ProcessInfo.processInfo.environment["SIMULATOR_MODEL_IDENTIFIER"]
        let isIPad = simulatorModel?.hasPrefix("iPad") ?? (UIDevice.current.userInterfaceIdiom == .pad)
        try XCTSkipUnless(isIPad, "iPad 플로팅 키보드 검증")
        openChat()
        let restingComposer = sendButton.frame
        let restingMessage = element("받은 메시지 30").frame

        focusField()
        let dockedWidth = keyboard.frame.width
        XCTAssertGreaterThan(restingComposer.minY - sendButton.frame.minY, 100, "도킹된 키보드 위로 이동")

        keyboard.pinch(withScale: 0.3, velocity: -1)
        pause(1.5)
        attachScreenshot("floating-keyboard")
        XCTAssertTrue(keyboard.exists, "플로팅 키보드 표시")
        XCTAssertLessThan(keyboard.frame.width, dockedWidth * 0.8, "핀치로 플로팅 키보드 전환")
        XCTAssertEqual(sendButton.frame.minY, restingComposer.minY, accuracy: 2, "입력창은 화면 하단에 배치")
        XCTAssertEqual(element("받은 메시지 30").frame.maxY, restingMessage.maxY, accuracy: 2, "최신 메시지는 입력창 바로 위에 배치")

        keyboard.pinch(withScale: 3, velocity: 1)
        pause(1.5)
        XCTAssertEqual(keyboard.frame.width, dockedWidth, accuracy: 2, "다시 도킹")
        XCTAssertGreaterThan(restingComposer.minY - sendButton.frame.minY, 100, "다시 키보드 위로 이동")
    }

    /// 목록을 키보드까지 끌어내리면 키보드가 손가락을 따라 내려가며 닫히고(`keyboardDismissMode.interactive`),
    /// 입력창도 함께 내려와 처음 자리로 돌아간다.
    func testDraggingTheListIntoTheKeyboardDismissesIt() {
        openChat()
        let sendBefore = sendButton.frame
        focusField()
        let x = app.frame.width / 2
        at(x, chatBar.frame.maxY + 150).press(forDuration: 0.05, thenDragTo: at(x, app.frame.height - 10),
                                              withVelocity: XCUIGestureVelocity(600), thenHoldForDuration: 0.1)
        XCTAssertTrue(keyboard.waitForNonExistence(timeout: 5), "끌어내리면 키보드가 내려감")
        pause(1)
        let sendDismissed = sendButton.frame
        attachScreenshot("drag-dismissed")
        log("CHECK drag dismissed: send \(sendDismissed) before \(sendBefore)")
        XCTAssertEqual(sendDismissed.maxY, sendBefore.maxY, accuracy: 1, "입력창이 처음 자리로 돌아옴")
    }

    /// 키보드가 올라온 채로 목록의 양 끝까지 스크롤된다. 맨 위 메시지는 내비게이션 바 아래, 최신 메시지는 입력창 위에서 멈춘다.
    func testTheListScrollsToBothEndsAboveTheComposer() {
        openChat()
        focusField()
        let bar = chatBar.frame
        for _ in 0..<10 { dragList(by: 300); pause(0.4) }
        pause(1.5)
        expectText("받은 메시지 1", "맨 위 메시지")
        let oldest = element("받은 메시지 1").frame
        attachScreenshot("oldest")
        log("CHECK oldest: \(oldest) bar \(bar)")
        XCTAssertGreaterThanOrEqual(oldest.minY, bar.maxY, "맨 위 메시지가 내비게이션 바 아래에서 멈춤")
        XCTAssertLessThan(oldest.minY, bar.maxY + 40, "맨 위 메시지가 바 바로 아래")

        for _ in 0..<10 { dragList(by: -300); pause(0.4) }
        pause(1.5)
        expectText("받은 메시지 30", "최신 메시지")
        let newest = element("받은 메시지 30").frame
        let send = sendButton.frame
        attachScreenshot("newest")
        log("CHECK newest: \(newest) send \(send) keyboard \(keyboard.frame)")
        XCTAssertTrue(keyboard.exists, "스크롤해도 키보드 유지")
        XCTAssertLessThan(newest.maxY, send.minY, "최신 메시지가 입력창 위에서 멈춤")
        XCTAssertGreaterThan(newest.maxY, send.minY - 40, "최신 메시지가 입력창 바로 위")
    }

    /// 여러 줄을 쓰면 입력창이 위로 늘어나고 목록의 최신 메시지도 그만큼 올라간다. 보내면 원래 높이로 돌아온다.
    /// `typeText`는 하드웨어 키보드 입력이라 iOS가 소프트웨어 키보드를 내릴 수 있다. 위치는 보내기 버튼을 기준으로 본다.
    func testTheBarGrowsWithItsText() {
        openChat()
        focusField()
        let gapBefore = sendButton.frame.minY - element("받은 메시지 30").frame.maxY
        app.typeText("1\n2\n3")
        pause(1.5)
        let gapGrown = sendButton.frame.minY - element("받은 메시지 30").frame.maxY
        attachScreenshot("grown")
        log("CHECK grown: gap \(gapGrown) before \(gapBefore) send \(sendButton.frame) keyboard \(keyboard.exists)")
        XCTAssertGreaterThan(gapGrown, gapBefore + 30, "입력창이 늘어나 최신 메시지가 그만큼 위로 올라감")
        sendButton.tap()
        expectText("1\n2\n3", "보낸 메시지")
        pause(1)
        let sent = element("1\n2\n3").frame
        log("CHECK sent multiline: \(sent) send \(sendButton.frame)")
        XCTAssertLessThan(sent.maxY, sendButton.frame.minY, "보낸 메시지가 입력창 위")
        XCTAssertGreaterThan(sent.maxY, sendButton.frame.minY - 40, "입력창이 원래 높이로 돌아와 메시지가 바로 위")
    }

    /// 입력창 위 액세서리는 입력창과 떨어져 있고, 키보드가 올라오면 간격을 유지한 채 함께 움직인다.
    func testTheAccessoryMovesWithTheComposer() {
        openChat()
        let sendBefore = sendButton.frame
        tap("상태 줄")
        expectText("상대방이 입력하고 있습니다", "액세서리")
        pause(1)
        let status = element("상대방이 입력하고 있습니다").frame
        attachScreenshot("accessory")
        log("CHECK accessory: \(status) send \(sendButton.frame) newest \(element("받은 메시지 30").frame)")
        XCTAssertEqual(sendButton.frame.minY, sendBefore.minY, accuracy: 1, "입력창 제자리")
        XCTAssertLessThan(status.maxY, sendBefore.minY - 14, "액세서리가 입력창과 떨어져 있음")
        XCTAssertLessThan(element("받은 메시지 30").frame.maxY, status.minY, "최신 메시지가 액세서리 위")

        focusField()
        let raised = element("상대방이 입력하고 있습니다").frame
        attachScreenshot("accessory-focused")
        log("CHECK accessory focused: \(raised) send \(sendButton.frame) keyboard \(keyboard.frame)")
        XCTAssertLessThan(sendButton.frame.maxY, keyboard.frame.minY + 1, "입력창이 키보드 위")
        XCTAssertEqual(sendButton.frame.minY - raised.maxY, sendBefore.minY - status.maxY, accuracy: 1, "간격 유지")
        XCTAssertLessThan(element("받은 메시지 30").frame.maxY, raised.minY, "최신 메시지가 액세서리 위")
    }

    /// 보낸 메시지가 키보드 위 입력창 바로 위에 나온다.
    func testSendingAMessageShowsItAboveTheComposer() {
        openChat()
        focusField()
        app.typeText("hello")
        pause(0.5)
        sendButton.tap()
        expectText("hello", "보낸 메시지")
        pause(1)
        let sent = element("hello").frame
        let send = sendButton.frame
        log("CHECK sent: message \(sent) send \(send) keyboard \(keyboard.frame)")
        XCTAssertLessThan(sent.maxY, send.minY, "보낸 메시지가 입력창 위")
        XCTAssertGreaterThan(sent.minY, chatBar.frame.maxY, "보낸 메시지가 내비게이션 바 아래")
    }
}
