// Renders a dark Apple Maps snapshot of Dallas for the frame's Map page.
//   mapsnap <out.png> [lat lon spanKm]
import MapKit
import AppKit

let a = CommandLine.arguments
let outPath = a.count > 1 ? a[1] : "map.png"
let lat = a.count > 3 ? Double(a[2])! : 32.7767, lon = a.count > 3 ? Double(a[3])! : -96.797
let km = a.count > 4 ? Double(a[4])! : 26
let W = a.count > 6 ? Double(a[5])! : 1280, H = a.count > 6 ? Double(a[6])! : 800
let o = MKMapSnapshotter.Options()
o.region = MKCoordinateRegion(center: CLLocationCoordinate2D(latitude: lat, longitude: lon), latitudinalMeters: km * 1000 * H / W, longitudinalMeters: km * 1000)
o.size = NSSize(width: W, height: H)
o.appearance = NSAppearance(named: .darkAqua)
if #available(macOS 13.0, *) {
    let c = MKStandardMapConfiguration(elevationStyle: .flat, emphasisStyle: .muted)
    c.pointOfInterestFilter = .excludingAll
    c.showsTraffic = true
    o.preferredConfiguration = c
}
let s = MKMapSnapshotter(options: o)
var done = false
s.start { snap, err in
    guard let snap = snap else { FileHandle.standardError.write("error: \(String(describing: err))\n".data(using: .utf8)!); exit(1) }
    let img = snap.image
    guard let tiff = img.tiffRepresentation, let rep = NSBitmapImageRep(data: tiff),
          let png = rep.representation(using: .png, properties: [:]) else { exit(1) }
    try! png.write(to: URL(fileURLWithPath: outPath))
    done = true
    exit(0)
}
RunLoop.main.run(until: Date().addingTimeInterval(30))
exit(done ? 0 : 1)
