// Exports your iCloud Photos Favorites (newest first) as 1600px JPEGs for the frame's slideshow.
//   photos <outDir> [max]
import Photos
import AppKit

let a = CommandLine.arguments
let out = URL(fileURLWithPath: a.count > 1 ? a[1] : "photos")
let maxN = a.count > 2 ? Int(a[2]) ?? 60 : 60
try? FileManager.default.createDirectory(at: out, withIntermediateDirectories: true)
let sem = DispatchSemaphore(value: 0)
var status = PHAuthorizationStatus.notDetermined
PHPhotoLibrary.requestAuthorization(for: .readWrite) { s in status = s; sem.signal() }
_ = sem.wait(timeout: .now() + 30)
guard status == .authorized || status == .limited else { print("{\"error\":\"no photos access\",\"status\":\(status.rawValue)}"); exit(2) }

let opts = PHFetchOptions()
opts.predicate = NSPredicate(format: "favorite == YES AND mediaType == %d", PHAssetMediaType.image.rawValue)
opts.sortDescriptors = [NSSortDescriptor(key: "creationDate", ascending: false)]
opts.fetchLimit = maxN
var assets = PHAsset.fetchAssets(with: opts)
var source = "favorites"
if assets.count == 0 {   // no favourites: newest photos instead
    let o2 = PHFetchOptions(); o2.predicate = NSPredicate(format: "mediaType == %d", PHAssetMediaType.image.rawValue)
    o2.sortDescriptors = [NSSortDescriptor(key: "creationDate", ascending: false)]; o2.fetchLimit = maxN
    assets = PHAsset.fetchAssets(with: o2); source = "recent"
}
let ro = PHImageRequestOptions()
ro.isSynchronous = true; ro.deliveryMode = .highQualityFormat; ro.isNetworkAccessAllowed = true; ro.resizeMode = .exact
var names: [String] = []
assets.enumerateObjects { asset, _, _ in
    let name = asset.localIdentifier.replacingOccurrences(of: "/", with: "_") + ".jpg"
    names.append(name)
    let dest = out.appendingPathComponent(name)
    if FileManager.default.fileExists(atPath: dest.path) { return }
    let target = CGSize(width: 1600, height: 1600)
    PHImageManager.default().requestImage(for: asset, targetSize: target, contentMode: .aspectFit, options: ro) { img, _ in
        guard let img = img, let tiff = img.tiffRepresentation, let rep = NSBitmapImageRep(data: tiff),
              let jpg = rep.representation(using: .jpeg, properties: [.compressionFactor: 0.82]) else { return }
        try? jpg.write(to: dest)
    }
}
// remove photos no longer in the set
if let existing = try? FileManager.default.contentsOfDirectory(atPath: out.path) {
    for f in existing where f.hasSuffix(".jpg") && !names.contains(f) { try? FileManager.default.removeItem(at: out.appendingPathComponent(f)) }
}
print("{\"ok\":true,\"source\":\"\(source)\",\"count\":\(names.count)}")
