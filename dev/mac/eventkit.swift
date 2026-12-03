// Reads Apple Calendar + Reminders (iCloud, synced from the iPhone) and prints JSON.
//   eventkit events            today's and tomorrow's events
//   eventkit reminders         open reminders
//   eventkit complete <id>     mark a reminder done
import EventKit
import Foundation

let store = EKEventStore()
let sem = DispatchSemaphore(value: 0)
var ok = false
let args = CommandLine.arguments
let wantReminders = args.count > 1 && args[1] != "events"
if #available(macOS 14.0, *) {
    if wantReminders { store.requestFullAccessToReminders { g, _ in ok = g; sem.signal() } }
    else { store.requestFullAccessToEvents { g, _ in ok = g; sem.signal() } }
} else {
    store.requestAccess(to: wantReminders ? .reminder : .event) { g, _ in ok = g; sem.signal() }
}
_ = sem.wait(timeout: .now() + 20)
guard ok else { print("{\"error\":\"no access\"}"); exit(2) }
let iso = ISO8601DateFormatter()
func out(_ o: Any) { let d = try! JSONSerialization.data(withJSONObject: o); print(String(data: d, encoding: .utf8)!) }

switch args.count > 1 ? args[1] : "events" {
case "events":
    let cal = Calendar.current
    let start = cal.startOfDay(for: Date())
    let end = cal.date(byAdding: .day, value: 2, to: start)!
    let skip: Set<String> = ["Birthdays", "Siri Suggestions", "Scheduled Reminders"]
    let cals = store.calendars(for: .event).filter { !skip.contains($0.title) }
    let evs = store.events(matching: store.predicateForEvents(withStart: start, end: end, calendars: cals))
    out(evs.map { e -> [String: Any] in
        let notes = (e.notes ?? "") + " " + (e.location ?? "") + " " + (e.url?.absoluteString ?? "")
        let link = notes.range(of: #"https://(meet\.google\.com|[\w.-]*zoom\.us|teams\.microsoft\.com)/[^\s<>"]+"#, options: .regularExpression).map { String(notes[$0]) }
        return ["id": e.eventIdentifier ?? UUID().uuidString, "title": e.title ?? "(No title)", "allDay": e.isAllDay,
                "start": iso.string(from: e.startDate), "end": iso.string(from: e.endDate),
                "location": (e.location?.isEmpty == false && link == nil) ? e.location! : NSNull(),
                "meetUrl": link ?? NSNull(), "calendar": e.calendar.title,
                "color": e.calendar.cgColor.flatMap { c -> String? in
                    guard let k = c.components, k.count >= 3 else { return nil }
                    return String(format: "#%02X%02X%02X", Int(k[0] * 255), Int(k[1] * 255), Int(k[2] * 255)) } ?? NSNull()]
    })
case "reminders":
    let p = store.predicateForIncompleteReminders(withDueDateStarting: nil, ending: nil, calendars: nil)
    var result: [[String: Any]] = []
    let s2 = DispatchSemaphore(value: 0)
    store.fetchReminders(matching: p) { rs in
        result = (rs ?? []).map { r in
            var due: Any = NSNull()
            if let dc = r.dueDateComponents, let d = Calendar.current.date(from: dc) { due = iso.string(from: d) }
            let col = r.calendar.cgColor.flatMap { c -> String? in
                guard let k = c.components, k.count >= 3 else { return nil }
                return String(format: "#%02X%02X%02X", Int(k[0] * 255), Int(k[1] * 255), Int(k[2] * 255)) }
            return ["id": r.calendarItemIdentifier, "title": r.title ?? "", "list": r.calendar.title, "color": col ?? NSNull(),
                    "due": due, "priority": r.priority, "flagged": false, "notes": r.notes ?? ""]
        }
        s2.signal()
    }
    _ = s2.wait(timeout: .now() + 20)
    out(result)
case "complete":
    guard args.count > 2, let r = store.calendarItem(withIdentifier: args[2]) as? EKReminder else { print("{\"ok\":false}"); exit(1) }
    r.isCompleted = true
    try? store.save(r, commit: true)
    print("{\"ok\":true}")
case "add":   // eventkit add <title> [list]
    guard args.count > 2 else { print("{\"ok\":false}"); exit(1) }
    let r = EKReminder(eventStore: store)
    r.title = args[2]
    let want = args.count > 3 ? args[3] : ""
    r.calendar = store.calendars(for: .reminder).first(where: { $0.title == want }) ?? store.defaultCalendarForNewReminders()
    do { try store.save(r, commit: true); print("{\"ok\":true,\"id\":\"\(r.calendarItemIdentifier)\"}") } catch { print("{\"ok\":false}"); exit(1) }
case "delete":
    guard args.count > 2, let r = store.calendarItem(withIdentifier: args[2]) as? EKReminder else { print("{\"ok\":false}"); exit(1) }
    do { try store.remove(r, commit: true); print("{\"ok\":true}") } catch { print("{\"ok\":false}"); exit(1) }
default: print("{}")
}
