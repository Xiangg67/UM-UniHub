package unihub.service;

import java.time.LocalDateTime;
import unihub.exception.InvalidInputException;
import unihub.exception.RecordNotFoundException;
import unihub.model.Notice;
import unihub.model.Reminder;
import unihub.util.DateUtil;
import unihub.util.TextUtil;

/**
 * Stores reminders in a plain Reminder[] array with a separate counter and
 * applies the reminder rules: one reminder per notice and time, no reminders
 * in the past, and pending reminders removed when their notice is deleted.
 */
public class ReminderManager {

    private Reminder[] reminders = new Reminder[20];
    private int reminderCount = 0;
    private int nextNumber = 1;

    /** Adds a reminder at the end of the array (used when loading the file). */
    public void add(Reminder reminder) {
        rememberId(reminder.getId());
        if (reminderCount == reminders.length) {
            grow();
        }
        reminders[reminderCount] = reminder;
        reminderCount++;
    }

    /**
     * Business rule 4: a notice with a future date gets a reminder automatically,
     * unless it already has one for that time. Returns the new reminder or null.
     */
    public Reminder createFromNotice(Notice notice, LocalDateTime now) {
        LocalDateTime due = notice.getEventTime();
        if (due == null || due.isBefore(now) || hasReminder(notice.getId(), due)) {
            return null;
        }
        Reminder reminder = new Reminder(newId(), notice.getId(), notice.getTitle(), due, notice.getVenue(), Reminder.PENDING);
        add(reminder);
        return reminder;
    }

    /** Adds a reminder chosen by the student, checking the input first. */
    public Reminder addReminder(String noticeId, String title, LocalDateTime due, String venue, LocalDateTime now)
            throws InvalidInputException {
        if (TextUtil.isBlank(title)) {
            throw new InvalidInputException("A reminder needs a title.");
        }
        if (due == null) {
            throw new InvalidInputException("A reminder needs a date and time.");
        }
        if (due.isBefore(now)) {
            throw new InvalidInputException("That time has already passed. Pick a time in the future.");
        }
        if (!TextUtil.isBlank(noticeId) && hasReminder(noticeId, due)) {
            throw new InvalidInputException("This notice already has a reminder at " + DateUtil.format(due) + ".");
        }
        Reminder reminder = new Reminder(newId(), TextUtil.safe(noticeId).trim(), title.trim(), due,
                TextUtil.safe(venue).trim(), Reminder.PENDING);
        add(reminder);
        return reminder;
    }

    /** True when the notice already has a reminder at exactly that time. */
    public boolean hasReminder(String noticeId, LocalDateTime due) {
        for (int i = 0; i < reminderCount; i++) {
            Reminder r = reminders[i];
            if (r.getNoticeId().equalsIgnoreCase(noticeId) && r.getDue().equals(due)) {
                return true;
            }
        }
        return false;
    }

    /** Ticks a reminder off. */
    public Reminder markDone(String id) throws RecordNotFoundException {
        Reminder reminder = findById(id);
        reminder.markDone();
        return reminder;
    }

    /** Finds a reminder by ID (not case-sensitive). */
    public Reminder findById(String id) throws RecordNotFoundException {
        String wanted = TextUtil.safe(id).trim();
        for (int i = 0; i < reminderCount; i++) {
            if (reminders[i].getId().equalsIgnoreCase(wanted)) {
                return reminders[i];
            }
        }
        throw new RecordNotFoundException("There is no reminder with ID \"" + wanted + "\".");
    }

    /** Business rule 6: deletes the pending reminders of a deleted notice. Returns how many. */
    public int removePendingForNotice(String noticeId) {
        return removePending(noticeId, null);
    }

    /**
     * Deletes a notice's pending reminders at exactly that time, for example
     * its automatic reminder when the student changes the notice's date.
     * Returns how many.
     */
    public int removePendingAt(String noticeId, LocalDateTime due) {
        return due == null ? 0 : removePending(noticeId, due);
    }

    /** Deletes a notice's pending reminders (only those at due, unless due is null), shifting the array left. */
    private int removePending(String noticeId, LocalDateTime due) {
        int removed = 0;
        int i = 0;
        while (i < reminderCount) {
            Reminder r = reminders[i];
            if (r.getNoticeId().equalsIgnoreCase(noticeId) && r.isPending() && (due == null || r.getDue().equals(due))) {
                for (int j = i; j < reminderCount - 1; j++) {
                    reminders[j] = reminders[j + 1];
                }
                reminders[reminderCount - 1] = null;
                reminderCount--;
                removed++;
            } else {
                i++;
            }
        }
        return removed;
    }

    /** Pending reminders due within the next days (overdue ones included), earliest first. */
    public Reminder[] upcoming(LocalDateTime now, int days) {
        LocalDateTime limit = now.plusDays(days);
        Reminder[] matches = new Reminder[reminderCount];
        int count = 0;
        for (int i = 0; i < reminderCount; i++) {
            Reminder r = reminders[i];
            if (r.isPending() && !r.getDue().isAfter(limit)) {
                matches[count] = r;
                count++;
            }
        }
        return sortedCopy(matches, count);
    }

    /** Every pending reminder, earliest first. */
    public Reminder[] pending() {
        Reminder[] matches = new Reminder[reminderCount];
        int count = 0;
        for (int i = 0; i < reminderCount; i++) {
            if (reminders[i].isPending()) {
                matches[count] = reminders[i];
                count++;
            }
        }
        return sortedCopy(matches, count);
    }

    /** All reminders (pending and done) that belong to one notice. */
    public Reminder[] forNotice(String noticeId) {
        Reminder[] matches = new Reminder[reminderCount];
        int count = 0;
        for (int i = 0; i < reminderCount; i++) {
            if (reminders[i].getNoticeId().equalsIgnoreCase(noticeId)) {
                matches[count] = reminders[i];
                count++;
            }
        }
        return sortedCopy(matches, count);
    }

    /** Counts pending reminders whose time has passed. */
    public int countOverdue(LocalDateTime now) {
        int count = 0;
        for (int i = 0; i < reminderCount; i++) {
            if (reminders[i].isOverdue(now)) {
                count++;
            }
        }
        return count;
    }

    public int getCount() {
        return reminderCount;
    }

    public Reminder get(int index) {
        return reminders[index];
    }

    /** Copies the first count reminders and sorts them by due time (insertion sort). */
    private static Reminder[] sortedCopy(Reminder[] source, int count) {
        Reminder[] result = new Reminder[count];
        for (int i = 0; i < count; i++) {
            result[i] = source[i];
        }
        for (int i = 1; i < count; i++) {
            Reminder current = result[i];
            int j = i - 1;
            while (j >= 0 && result[j].getDue().isAfter(current.getDue())) {
                result[j + 1] = result[j];
                j--;
            }
            result[j + 1] = current;
        }
        return result;
    }

    /** Doubles the array when it is full. */
    private void grow() {
        Reminder[] bigger = new Reminder[reminders.length * 2];
        for (int i = 0; i < reminderCount; i++) {
            bigger[i] = reminders[i];
        }
        reminders = bigger;
    }

    /** Creates the next ID: R0001, R0002, ... */
    private String newId() {
        String id = String.format("R%04d", nextNumber);
        nextNumber++;
        return id;
    }

    /** After loading, makes sure new IDs continue after the highest loaded ID. */
    private void rememberId(String id) {
        if (id != null && id.length() > 1 && Character.toUpperCase(id.charAt(0)) == 'R') {
            try {
                int number = Integer.parseInt(id.substring(1));
                if (number >= nextNumber) {
                    nextNumber = number + 1;
                }
            } catch (NumberFormatException e) {
                // not one of our numbered IDs
            }
        }
    }
}
