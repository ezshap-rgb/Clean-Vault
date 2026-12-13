import SwiftUI

struct RootView: View {
    @EnvironmentObject private var lang: LanguageManager
    @EnvironmentObject private var auth: GoogleAuthManager
    @EnvironmentObject private var repo: FilingRepository

    @State private var currentScreen: AppScreen = .home
    @State private var showSettings = false
    @State private var showTrash = false

    @State private var docToRename: FilingDocument?
    @State private var docToDelete: FilingDocument?
    @State private var noteDocToView: FilingDocument?
    @State private var activeNoteText: String?
    @State private var activeNotePin: String?
    @State private var isEditingNote = false

    @State private var quickLookItem: QuickLookItem?
    @State private var shareItem: ShareSheetItem?
    @State private var pendingPinAction: PendingPinAction?
    @State private var postPinContinuation: (() -> Void)?

    private var s: AppStrings { lang.strings }

    var body: some View {
        ZStack {
            CleanFilingTheme.clayAppBg
                .ignoresSafeArea()

            Group {
                switch currentScreen {
                case .home:
                    HomeView(
                        onOpenFileIn: { currentScreen = .fileIn },
                        onOpenEssentials: { currentScreen = .essentials },
                        onOpenTemporary: { currentScreen = .temporary },
                        onOpenLocked: { currentScreen = .locked },
                        onOpenCabinet: { currentScreen = .cabinet },
                        onOpenSettings: { showSettings = true }
                    )
                case .fileIn:
                    FileIntakeView(
                        onBack: { currentScreen = .home },
                        onFiled: { currentScreen = .cabinet }
                    )
                case .essentials:
                    EssentialsView(
                        onBack: { currentScreen = .home },
                        onOpenDoc: { handleOpenDoc($0) },
                        onShareDoc: { handleShareDoc($0) },
                        onEditDoc: { handleEditDoc($0) },
                        onToggleLock: { handleToggleLock($0) },
                        onDeleteDoc: { handleDeleteDoc($0) }
                    )
                case .temporary:
                    TemporaryView(
                        onBack: { currentScreen = .home },
                        onOpenDoc: { handleOpenDoc($0) },
                        onShareDoc: { handleShareDoc($0) },
                        onEditDoc: { handleEditDoc($0) },
                        onToggleLock: { handleToggleLock($0) },
                        onDeleteDoc: { handleDeleteDoc($0) }
                    )
                case .locked:
                    LockedView(
                        onBack: { currentScreen = .home },
                        onOpenDoc: { handleOpenDoc($0) },
                        onShareDoc: { handleShareDoc($0) },
                        onEditDoc: { handleEditDoc($0) },
                        onToggleLock: { handleToggleLock($0) },
                        onDeleteDoc: { handleDeleteDoc($0) }
                    )
                case .cabinet:
                    CabinetView(
                        onBack: { currentScreen = .home },
                        onOpenTrash: { showTrash = true },
                        onOpenDoc: { handleOpenDoc($0) },
                        onShareDoc: { handleShareDoc($0) },
                        onEditDoc: { handleEditDoc($0) },
                        onToggleLock: { handleToggleLock($0) },
                        onDeleteDoc: { handleDeleteDoc($0) }
                    )
                }
            }
            .padding(.horizontal, 16)
            .padding(.vertical, 8)

            // Floating Toast Banner
            if let toast = repo.toastMessage {
                VStack {
                    Spacer()
                    Text(toast)
                        .font(.system(size: 13.5, weight: .bold))
                        .foregroundColor(.white)
                        .padding(.horizontal, 18)
                        .padding(.vertical, 11)
                        .background(CleanFilingTheme.textDark.opacity(0.92))
                        .clipShape(Capsule())
                        .shadow(color: Color.black.opacity(0.2), radius: 8, x: 0, y: 4)
                        .padding(.bottom, 26)
                }
                .transition(.move(edge: .bottom).combined(with: .opacity))
                .animation(.easeInOut(duration: 0.2), value: repo.toastMessage)
            }
        }
        .sheet(isPresented: $showSettings) {
            SettingsSheetView()
                .environment(\.layoutDirection, lang.layoutDirection)
        }
        .sheet(isPresented: $showTrash) {
            TrashSheetView()
                .environment(\.layoutDirection, lang.layoutDirection)
        }
        .sheet(item: $docToRename) { doc in
            RenameSheetView(doc: doc)
                .environment(\.layoutDirection, lang.layoutDirection)
        }
        .sheet(item: $noteDocToView) { doc in
            NoteViewerSheetView(
                doc: doc,
                startInEditMode: isEditingNote,
                initialText: activeNoteText,
                lockPin: activeNotePin
            )
            .environment(\.layoutDirection, lang.layoutDirection)
        }
        .sheet(item: $pendingPinAction, onDismiss: {
            if let next = postPinContinuation {
                postPinContinuation = nil
                next()
            }
        }) { action in
            let needsSetup: Bool = {
                if case .lock = action { return !repo.hasLockPin() }
                return false
            }()
            PinCodeSheetView(
                isSetupMode: needsSetup,
                isChangeMode: false,
                onVerifyCurrentPin: { repo.verifyLockPin($0) },
                onSubmitPin: { _, pin in
                    switch action {
                    case .open(let doc):
                        if doc.isTextNote {
                            let text = try await repo.readNoteText(for: doc, pin: pin)
                            postPinContinuation = {
                                activeNoteText = text
                                activeNotePin = pin
                                isEditingNote = false
                                noteDocToView = doc
                            }
                        } else {
                            let tempURL = try await repo.prepareDecryptedTempFile(for: doc, pin: pin)
                            postPinContinuation = {
                                quickLookItem = QuickLookItem(url: tempURL, title: doc.name)
                            }
                        }
                    case .share(let doc):
                        let tempURL = try await repo.prepareDecryptedTempFile(for: doc, pin: pin)
                        postPinContinuation = {
                            shareItem = ShareSheetItem(url: tempURL)
                        }
                    case .edit(let doc):
                        if doc.isTextNote {
                            let text = try await repo.readNoteText(for: doc, pin: pin)
                            postPinContinuation = {
                                activeNoteText = text
                                activeNotePin = pin
                                isEditingNote = true
                                noteDocToView = doc
                            }
                        } else {
                            if repo.hasLockPin() && !repo.verifyLockPin(pin) {
                                throw LockCryptoError.incorrectPin
                            }
                            if FileManager.default.fileExists(atPath: repo.fileURL(for: doc).path) || !repo.hasLockPin() {
                                let tempURL = try await repo.prepareDecryptedTempFile(for: doc, pin: pin)
                                try? FileManager.default.removeItem(at: tempURL)
                            }
                            postPinContinuation = {
                                docToRename = doc
                            }
                        }
                    case .delete(let doc):
                        if repo.hasLockPin() && !repo.verifyLockPin(pin) {
                            throw LockCryptoError.incorrectPin
                        }
                        if FileManager.default.fileExists(atPath: repo.fileURL(for: doc).path) || !repo.hasLockPin() {
                            let tempURL = try await repo.prepareDecryptedTempFile(for: doc, pin: pin)
                            try? FileManager.default.removeItem(at: tempURL)
                        }
                        postPinContinuation = {
                            docToDelete = doc
                        }
                    case .lock(let doc):
                        if repo.hasLockPin() && !repo.verifyLockPin(pin) {
                            throw LockCryptoError.incorrectPin
                        }
                        try await repo.lockDocument(docId: doc.id, pin: pin)
                        repo.showToast(s.fileLockedToast)
                        if repo.hasCloudConnection {
                            Task { await repo.syncWithCloud(silent: true) }
                        }
                    case .unlock(let doc):
                        try await repo.unlockDocument(docId: doc.id, pin: pin)
                        repo.showToast(s.fileUnlockedToast)
                        if repo.hasCloudConnection {
                            Task { await repo.syncWithCloud(silent: true) }
                        }
                    }
                }
            )
            .environment(\.layoutDirection, lang.layoutDirection)
        }
        .sheet(item: $quickLookItem) { item in
            QuickLookPreview(item: item)
                .ignoresSafeArea()
        }
        .sheet(item: $shareItem) { item in
            ShareSheetView(activityItems: [item.url])
        }
        .alert(
            s.deleteConfirmTitle,
            isPresented: Binding(
                get: { docToDelete != nil },
                set: { if !$0 { docToDelete = nil } }
            ),
            presenting: docToDelete
        ) { doc in
            Button(s.moveToTrash, role: .destructive) {
                Task {
                    let moved = await repo.moveToTrash(docId: doc.id)
                    if moved, repo.hasCloudConnection {
                        await repo.syncWithCloud(silent: true)
                    }
                }
            }
            Button(s.cancel, role: .cancel) {}
        } message: { doc in
            Text(s.deleteConfirmMessage(doc.name))
        }
    }

    private func handleOpenDoc(_ doc: FilingDocument) {
        if repo.isEffectivelyLocked(doc) {
            pendingPinAction = .open(doc)
            return
        }
        if doc.isTextNote {
            activeNoteText = nil
            activeNotePin = nil
            isEditingNote = false
            noteDocToView = doc
            return
        }
        let url = repo.fileURL(for: doc)
        if FileManager.default.fileExists(atPath: url.path) {
            quickLookItem = QuickLookItem(url: url, title: doc.name)
        } else if let webLink = doc.driveFileUrl, let remoteURL = URL(string: webLink) {
            UIApplication.shared.open(remoteURL)
        } else {
            repo.showToast(s.syncIncomplete)
        }
    }

    private func handleShareDoc(_ doc: FilingDocument) {
        if repo.isEffectivelyLocked(doc) {
            pendingPinAction = .share(doc)
            return
        }
        if let shareURL = repo.prepareShareURL(for: doc) {
            shareItem = ShareSheetItem(url: shareURL)
        } else {
            repo.showToast(s.syncIncomplete)
        }
    }

    private func handleEditDoc(_ doc: FilingDocument) {
        if repo.isEffectivelyLocked(doc) {
            pendingPinAction = .edit(doc)
            return
        }
        if doc.isTextNote {
            activeNoteText = nil
            activeNotePin = nil
            isEditingNote = true
            noteDocToView = doc
        } else {
            docToRename = doc
        }
    }

    private func handleToggleLock(_ doc: FilingDocument) {
        if repo.isEffectivelyLocked(doc) {
            pendingPinAction = .unlock(doc)
        } else {
            pendingPinAction = .lock(doc)
        }
    }

    private func handleDeleteDoc(_ doc: FilingDocument) {
        if repo.isEffectivelyLocked(doc) {
            pendingPinAction = .delete(doc)
        } else {
            docToDelete = doc
        }
    }
}

private enum PendingPinAction: Identifiable {
    case open(FilingDocument)
    case share(FilingDocument)
    case edit(FilingDocument)
    case delete(FilingDocument)
    case lock(FilingDocument)
    case unlock(FilingDocument)

    var id: String {
        switch self {
        case .open(let d): return "open_\(d.id)"
        case .share(let d): return "share_\(d.id)"
        case .edit(let d): return "edit_\(d.id)"
        case .delete(let d): return "delete_\(d.id)"
        case .lock(let d): return "lock_\(d.id)"
        case .unlock(let d): return "unlock_\(d.id)"
        }
    }
}
