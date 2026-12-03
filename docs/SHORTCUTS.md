# iPhone Shortcuts for Glance

These keep Reminders and Calendar flowing between your iPhone and the frame while your Mac is asleep.
When the Mac is awake it syncs on its own (every 20 s); the phone fills the gaps. The frame always shows
the newest copy, and a change made on the frame goes to the Mac if it's awake, otherwise to the phone.

You need two values from `scripts/setup-cloud.sh`:
- **URL**: `https://us-central1-<your-project>.cloudfunctions.net/glanceIngest`
- **KEY**: the frame key (keep it private)

Every request below is one **Get Contents of URL** action set up the same way:
Method **POST** · Headers: `x-glance-key` = KEY · Request Body **JSON**.

---

## 1. Glance Reminders (two-way)

Create a shortcut named **Glance Reminders**:

1. **Find Reminders** where *Is Not Completed*. Sort by *Due Date*, limit off.
2. **Repeat with Each** (Reminders):
   - **Format Date**: *Due Date* of Repeat Item, Date Format **ISO 8601**.
   - **Dictionary**: `title` → Repeat Item › *Title*, `list` → Repeat Item › *List*, `due` → Formatted Date.
3. **End Repeat**.
4. **Get Contents of URL** (setup above), JSON body: `type` (Text) = `reminders`, `items` (Array) = *Repeat Results*.
5. Changes made on the frame come back in the answer:
   - **Get Dictionary Value** `completeText` from *Contents of URL* → **Split Text** by *New Lines* →
     **Repeat with Each** → **Find Reminders** where *Title is Repeat Item* and *Is Not Completed*, limit 1 →
     **Set Is Completed** (Edit Reminder › Is Completed = on) → **End Repeat**.
   - **Get Dictionary Value** `deleteText` → **Split Text** by *New Lines* → **Repeat with Each** →
     **Find Reminders** where *Title is Repeat Item*, limit 1 → **Remove Reminders** (turn off *Confirm*) → **End Repeat**.
   - **Get Dictionary Value** `addText` → **Split Text** by *New Lines* → **Repeat with Each** →
     **If** Repeat Item *has any value* → **Add New Reminder** (Title = Repeat Item, List = your main list) → **End If** → **End Repeat**.

Automations (Shortcuts › Automation › **+** › choose **Run Immediately**, Notify off):
- **App** › Reminders › *Is Closed* → run Glance Reminders.
- **Time of Day** › 7:00 AM, daily → run Glance Reminders. Add more for every 2 hours you want (9, 11, 1, 3, 5, 7, 9, 11).

## 2. Glance Calendar

Create a shortcut named **Glance Calendar**:

1. **Find Calendar Events** where *Start Date is in the next 2 days*, sort by *Start Date*, limit 60.
2. **Repeat with Each**:
   - **Format Date** *Start Date* (ISO 8601) and **Format Date** *End Date* (ISO 8601).
   - **Dictionary**: `title` → *Title*, `start` → formatted start, `end` → formatted end,
     `allDay` → *Is All Day*, `location` → *Location*, `calendar` → *Calendar*.
3. **End Repeat**.
4. **Get Contents of URL**, JSON body: `type` (Text) = `events`, `items` (Array) = *Repeat Results*.

Automations: **App** › Calendar › *Is Closed*, and the same **Time of Day** times as Reminders.

## 3. Arrived at the gym (optional)

Stops the frame's gym nudges for the day.
**Automation** › **Arrive** › your gym › Run Immediately → **Get Contents of URL**, JSON body: `type` = `arrived`.

---

### Good to know
- Automations run only after the phone has been unlocked once since it restarted.
- Reminders are matched by title on the phone (Shortcuts can't see their internal ids). Two open reminders
  with the same title: the first one is completed.
- Photos still come from the Mac. All your favourites are already stored on the frame.
