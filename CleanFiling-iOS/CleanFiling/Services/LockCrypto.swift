import CommonCrypto
import CryptoKit
import Foundation
import Security

enum LockCryptoError: LocalizedError {
    case incorrectPin
    case keyDerivationFailed
    case fileNotFound
    case randomGenerationFailed

    var errorDescription: String? {
        switch self {
        case .incorrectPin:
            return "Incorrect PIN"
        case .keyDerivationFailed:
            return "Failed to derive encryption key."
        case .fileNotFound:
            return "File not available locally."
        case .randomGenerationFailed:
            return "Failed to generate cryptographic random bytes."
        }
    }
}

enum LockCrypto {
    // 6-byte magic "CFENC1" + 16-byte salt + 12-byte GCM IV + 16-byte GCM tag minimum
    private static let magic = Data("CFENC1".utf8)
    private static let saltBytes = 16
    private static let ivBytes = 12
    private static let tagBytes = 16
    private static let pbkdf2Iterations = 100_000
    private static let keyByteCount = 32
    private static let headerSize = 6 + saltBytes + ivBytes // 34 bytes
    private static let minEncryptedBytes = headerSize + tagBytes // 50 bytes

    static func isEncrypted(_ data: Data) -> Bool {
        guard data.count >= minEncryptedBytes else { return false }
        return data.prefix(magic.count) == magic
    }

    static func isEncryptedFile(at url: URL) -> Bool {
        guard let handle = try? FileHandle(forReadingFrom: url) else { return false }
        defer { try? handle.close() }
        guard let attrs = try? FileManager.default.attributesOfItem(atPath: url.path),
              let fileSize = attrs[.size] as? NSNumber,
              fileSize.intValue >= minEncryptedBytes else {
            return false
        }
        let prefix = handle.readData(ofLength: magic.count)
        return prefix == magic
    }

    static func generateSaltBase64() throws -> String {
        let salt = try randomBytes(count: saltBytes)
        return salt.base64EncodedString()
    }

    static func hashPin(_ pin: String, saltBase64: String) throws -> String {
        guard let salt = Data(base64Encoded: saltBase64) else {
            throw LockCryptoError.keyDerivationFailed
        }
        let derived = try deriveKeyBytes(pin: pin, salt: salt)
        return derived.base64EncodedString()
    }

    static func verifyPinHash(_ pin: String, saltBase64: String, expectedHash: String) -> Bool {
        guard
            let expected = Data(base64Encoded: expectedHash),
            let actualBase64 = try? hashPin(pin, saltBase64: saltBase64),
            let actual = Data(base64Encoded: actualBase64),
            expected.count == actual.count
        else {
            return false
        }
        var diff: UInt8 = 0
        for (a, b) in zip(expected, actual) {
            diff |= (a ^ b)
        }
        return diff == 0
    }

    static func encrypt(_ plainData: Data, pin: String) throws -> Data {
        if isEncrypted(plainData) { return plainData }
        let salt = try randomBytes(count: saltBytes)
        let iv = try randomBytes(count: ivBytes)
        let keyBytes = try deriveKeyBytes(pin: pin, salt: salt)
        let key = SymmetricKey(data: keyBytes)
        let nonce = try AES.GCM.Nonce(data: iv)
        let sealed = try AES.GCM.seal(plainData, using: key, nonce: nonce)

        var out = Data()
        out.reserveCapacity(headerSize + sealed.ciphertext.count + sealed.tag.count)
        out.append(magic)
        out.append(salt)
        out.append(iv)
        out.append(sealed.ciphertext)
        out.append(sealed.tag)
        return out
    }

    static func decrypt(_ encryptedData: Data, pin: String) throws -> Data {
        if !isEncrypted(encryptedData) { return encryptedData }
        let saltStart = magic.count
        let ivStart = saltStart + saltBytes
        let cipherStart = headerSize
        let tagStart = encryptedData.count - tagBytes

        guard tagStart >= cipherStart else {
            throw LockCryptoError.incorrectPin
        }

        let salt = encryptedData.subdata(in: saltStart..<ivStart)
        let iv = encryptedData.subdata(in: ivStart..<cipherStart)
        let ciphertext = encryptedData.subdata(in: cipherStart..<tagStart)
        let tag = encryptedData.subdata(in: tagStart..<encryptedData.count)

        do {
            let keyBytes = try deriveKeyBytes(pin: pin, salt: salt)
            let key = SymmetricKey(data: keyBytes)
            let nonce = try AES.GCM.Nonce(data: iv)
            let box = try AES.GCM.SealedBox(nonce: nonce, ciphertext: ciphertext, tag: tag)
            return try AES.GCM.open(box, using: key)
        } catch {
            throw LockCryptoError.incorrectPin
        }
    }

    static func encryptFileInPlace(at url: URL, pin: String) throws {
        let plain = try Data(contentsOf: url)
        if isEncrypted(plain) { return }
        let encrypted = try encrypt(plain, pin: pin)
        try encrypted.write(to: url, options: .atomic)
    }

    static func decryptFileInPlace(at url: URL, pin: String) throws {
        let encrypted = try Data(contentsOf: url)
        if !isEncrypted(encrypted) { return }
        let plain = try decrypt(encrypted, pin: pin)
        try plain.write(to: url, options: .atomic)
    }

    static func decryptToTempFile(sourceURL: URL, doc: FilingDocument, pin: String) throws -> URL {
        guard FileManager.default.fileExists(atPath: sourceURL.path) else {
            throw LockCryptoError.fileNotFound
        }
        let encrypted = try Data(contentsOf: sourceURL)
        let plain = try decrypt(encrypted, pin: pin)

        let previewDir = FileManager.default.temporaryDirectory
            .appendingPathComponent("unlocked_preview", isDirectory: true)
        let lowerMime = doc.mimeType.lowercased()
        let ext: String
        if lowerMime.contains("pdf") {
            ext = "pdf"
        } else if lowerMime.contains("text") {
            ext = "txt"
        } else if lowerMime.contains("png") {
            ext = "png"
        } else if lowerMime.contains("image") {
            ext = "jpg"
        } else if !sourceURL.pathExtension.isEmpty {
            ext = sourceURL.pathExtension
        } else {
            ext = "bin"
        }

        let runDir = previewDir.appendingPathComponent(UUID().uuidString, isDirectory: true)
        try FileManager.default.createDirectory(at: runDir, withIntermediateDirectories: true)
        let safeBase = FilenameSanitizer.sanitizeFileBaseName(doc.name, ext: ext)
        let outURL = runDir.appendingPathComponent("\(safeBase).\(ext)")
        try plain.write(to: outURL, options: .atomic)
        return outURL
    }

    private static func randomBytes(count: Int) throws -> Data {
        var bytes = [UInt8](repeating: 0, count: count)
        let result = SecRandomCopyBytes(kSecRandomDefault, count, &bytes)
        guard result == errSecSuccess else {
            throw LockCryptoError.randomGenerationFailed
        }
        return Data(bytes)
    }

    private static func deriveKeyBytes(pin: String, salt: Data) throws -> Data {
        let passwordData = Data(pin.utf8)
        var derivedBytes = [UInt8](repeating: 0, count: keyByteCount)
        let status: Int32 = passwordData.withUnsafeBytes { passRaw in
            salt.withUnsafeBytes { saltRaw in
                let passPtr = passRaw.bindMemory(to: Int8.self).baseAddress
                let saltPtr = saltRaw.bindMemory(to: UInt8.self).baseAddress
                return CCKeyDerivationPBKDF(
                    CCPBKDFAlgorithm(kCCPBKDF2),
                    passPtr,
                    passwordData.count,
                    saltPtr,
                    salt.count,
                    CCPseudoRandomAlgorithm(kCCPRFHmacAlgSHA256),
                    UInt32(pbkdf2Iterations),
                    &derivedBytes,
                    keyByteCount
                )
            }
        }
        guard status == kCCSuccess else {
            throw LockCryptoError.keyDerivationFailed
        }
        return Data(derivedBytes)
    }
}
