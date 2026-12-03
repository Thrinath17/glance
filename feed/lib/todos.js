// Reminders arrive from the iPhone Shortcut as a list; done ticks from the frame wait in a queue
// until the Shortcut picks them up. Pure, tested.
export function normalizeReminders(input, now = new Date()) {
  const list = Array.isArray(input) ? input : [];
  const today = now.toISOString().slice(0, 10);
  return list.slice(0, 200).map((r, i) => {
    const title = String(r.title || r.name || '').trim().slice(0, 140);
    const due = r.due ? String(r.due) : null;
    return {
      id: String(r.id || `${title}|${r.list || ''}`).slice(0, 200) || `r${i}`,
      title, list: String(r.list || 'Reminders').slice(0, 60), color: r.color || null,
      due, priority: Number(r.priority) || 0, flagged: !!r.flagged,
      overdue: !!due && due.slice(0, 10) < today,
      dueToday: !!due && due.slice(0, 10) === today,
    };
  }).filter(r => r.title);
}

// Sort for a glance: overdue, today, flagged, priority, then the rest. Hides ones ticked on the frame.
export function forGlance(todos, doneIds = []) {
  const done = new Set(doneIds);
  const rank = t => (t.overdue ? 0 : t.dueToday ? 1 : t.flagged ? 2 : t.priority ? 3 : 4);
  return todos.filter(t => !done.has(t.id)).sort((a, b) => rank(a) - rank(b) || String(a.due || '9').localeCompare(String(b.due || '9')));
}
