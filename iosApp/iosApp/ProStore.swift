import Foundation
import StoreKit
import UIKit
import Shared

/// Rama Chess Analyser Pro (Rs 199 a month, auto-renewing) with StoreKit 2. No login: the purchase belongs to
/// the user's Apple ID, so a reinstall or a new iPhone finds it again (currentEntitlements at every start,
/// plus "Restore Purchases"). A payment that finishes while the app is closed arrives through Transaction.updates.
final class ProStore: NSObject, IosStore {
    static let productId = "com.ramachess.analyser.pro.monthly"
    private var product: Product?
    private var updates: _Concurrency.Task<Void, Never>?

    func start() {
        updates = _Concurrency.Task.detached { [weak self] in
            for await result in Transaction.updates {
                if case .verified(let t) = result { await t.finish() }
                await self?.refresh(error: nil)
            }
        }
        _Concurrency.Task { await loadProduct(); await refresh(error: nil) }
    }

    private func loadProduct() async {
        product = try? await Product.products(for: [ProStore.productId]).first
    }

    /// Asks Apple which subscriptions this Apple ID has, and tells the shared code.
    private func refresh(error: String?) async {
        var active = false
        for await result in Transaction.currentEntitlements {
            if case .verified(let t) = result, t.productID == ProStore.productId, t.revocationDate == nil {
                if let exp = t.expirationDate, exp < Date() { continue }
                active = true
            }
        }
        let price = product?.displayPrice
        await MainActor.run { IosStoreBridge.shared.report(isActive: active, price: price, error: error) }
    }

    func purchase() {
        _Concurrency.Task {
            if product == nil { await loadProduct() }
            guard let product else {
                await refresh(error: "The App Store is not reachable. Please try again.")
                return
            }
            do {
                switch try await product.purchase() {
                case .success(let result):
                    if case .verified(let t) = result { await t.finish() }
                    await refresh(error: nil)
                case .pending:
                    await refresh(error: "The purchase is waiting for approval (Ask to Buy or the bank).")
                case .userCancelled:
                    await refresh(error: nil)
                @unknown default:
                    await refresh(error: nil)
                }
            } catch {
                await refresh(error: error.localizedDescription)
            }
        }
    }

    func restore() {
        _Concurrency.Task {
            do { try await StoreKit.AppStore.sync() } catch { }
            await refresh(error: nil)
        }
    }

    func manage() {
        _Concurrency.Task { @MainActor in
            guard let scene = UIApplication.shared.connectedScenes.first as? UIWindowScene else { return }
            try? await StoreKit.AppStore.showManageSubscriptions(in: scene)
            await self.refresh(error: nil)
        }
    }
}
