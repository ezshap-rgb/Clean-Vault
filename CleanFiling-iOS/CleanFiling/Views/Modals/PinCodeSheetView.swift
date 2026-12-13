import SwiftUI

struct PinCodeSheetView: View {
    @Environment(\.dismiss) private var dismiss
    @EnvironmentObject private var lang: LanguageManager

    let isSetupMode: Bool
    let isChangeMode: Bool
    let onVerifyCurrentPin: (String) -> Bool
    let onSubmitPin: (_ oldPin: String?, _ pin: String) async throws -> Void

    @State private var stage: Int = 1 // 0 = current, 1 = enter/new, 2 = confirm
    @State private var verifiedOldPin: String?
    @State private var firstPin = ""
    @State private var currentInput = ""
    @State private var errorMsg: String?
    @State private var isBusy = false

    private var s: AppStrings { lang.strings }

    private var titleText: String {
        switch stage {
        case 0:
            return s.enterCurrentPin
        case 1:
            if isChangeMode { return s.enterNewPin }
            return isSetupMode ? s.createPin : s.enterPin
        default:
            return s.confirmPin
        }
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 18) {
                Spacer(minLength: 8)

                ZStack {
                    Circle()
                        .fill(CleanFilingTheme.softBlueBg)
                        .frame(width: 56, height: 56)
                    Image(systemName: "lock.fill")
                        .font(.system(size: 24, weight: .bold))
                        .foregroundColor(CleanFilingTheme.lockBlue)
                }

                Text(titleText)
                    .font(.system(size: 18, weight: .black))
                    .foregroundColor(CleanFilingTheme.textDark)
                    .multilineTextAlignment(.center)

                // 4 PIN Dots
                HStack(spacing: 16) {
                    ForEach(0..<4, id: \.self) { idx in
                        let filled = idx < currentInput.count
                        Circle()
                            .fill(filled ? CleanFilingTheme.lockBlue : Color.clear)
                            .frame(width: 16, height: 16)
                            .overlay(
                                Circle()
                                    .stroke(
                                        filled ? CleanFilingTheme.lockBlue : CleanFilingTheme.textSubtle.opacity(0.45),
                                        lineWidth: 2
                                    )
                            )
                    }
                }

                Group {
                    if let errorMsg, !errorMsg.isEmpty {
                        Text(errorMsg)
                            .font(.system(size: 13, weight: .bold))
                            .foregroundColor(CleanFilingTheme.roseRed)
                            .multilineTextAlignment(.center)
                    } else if isBusy {
                        ProgressView()
                            .tint(CleanFilingTheme.lockBlue)
                    } else {
                        Text(" ")
                            .font(.system(size: 13))
                    }
                }
                .frame(minHeight: 22)

                // Numeric Keypad (always LTR)
                VStack(spacing: 12) {
                    keypadRow(["1", "2", "3"])
                    keypadRow(["4", "5", "6"])
                    keypadRow(["7", "8", "9"])
                    keypadRow(["C", "0", "⌫"])
                }
                .environment(\.layoutDirection, .leftToRight)

                Spacer(minLength: 8)
            }
            .padding(22)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button(s.cancel) { dismiss() }
                        .disabled(isBusy)
                }
            }
            .onAppear {
                stage = isChangeMode ? 0 : 1
            }
        }
    }

    private func keypadRow(_ keys: [String]) -> some View {
        HStack(spacing: 18) {
            ForEach(keys, id: \.self) { key in
                Button(action: { handleKeyTap(key) }) {
                    Text(key)
                        .font(.system(size: (key == "C" || key == "⌫") ? 18 : 22, weight: .bold))
                        .foregroundColor(key == "C" ? CleanFilingTheme.roseRed : CleanFilingTheme.textDark)
                        .frame(width: 68, height: 68)
                        .background(CleanFilingTheme.surfaceRaised)
                        .clipShape(Circle())
                }
                .buttonStyle(.plain)
                .disabled(isBusy)
            }
        }
    }

    private func handleKeyTap(_ key: String) {
        if key == "C" {
            currentInput = ""
            errorMsg = nil
            return
        }
        if key == "⌫" {
            if !currentInput.isEmpty {
                currentInput.removeLast()
            }
            return
        }
        guard currentInput.count < 4 else { return }
        errorMsg = nil
        currentInput.append(key)
        guard currentInput.count == 4 else { return }

        let entered = currentInput
        switch stage {
        case 0:
            if onVerifyCurrentPin(entered) {
                verifiedOldPin = entered
                currentInput = ""
                stage = 1
            } else {
                currentInput = ""
                errorMsg = s.incorrectPin
            }
        case 1:
            if isSetupMode || isChangeMode {
                firstPin = entered
                currentInput = ""
                stage = 2
            } else {
                submitFinal(oldPin: nil, pin: entered)
            }
        default:
            if entered != firstPin {
                currentInput = ""
                errorMsg = s.pinsDoNotMatch
            } else {
                submitFinal(oldPin: verifiedOldPin, pin: entered)
            }
        }
    }

    private func submitFinal(oldPin: String?, pin: String) {
        isBusy = true
        Task {
            do {
                try await onSubmitPin(oldPin, pin)
                await MainActor.run {
                    isBusy = false
                    dismiss()
                }
            } catch {
                await MainActor.run {
                    isBusy = false
                    currentInput = ""
                    if let lockErr = error as? LockCryptoError, lockErr == .incorrectPin {
                        errorMsg = s.incorrectPin
                    } else {
                        errorMsg = error.localizedDescription
                    }
                }
            }
        }
    }
}
