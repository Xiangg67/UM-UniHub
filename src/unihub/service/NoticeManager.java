package unihub.service;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import unihub.exception.RecordNotFoundException;
import unihub.model.Notice;
import unihub.util.TextUtil;

/**
 * Stores every notice in a plain Notice[] array with a separate counter
 * (no ArrayList) and implements adding, merging duplicates, deleting,
 * searching, filtering and sorting with simple loops.
 *
 * It also remembers the source IDs of messages already imported, so a
 * Spectrum post or a Windows notification is never imported twice, even
 * after the student deletes it.
 */
public class NoticeManager {

    /** Business rule 2: notices sharing this share of keywords are the same notice. */
    public static final double DUPLICATE_THRESHOLD = 0.7;

    /** Business rule 2: only notices received within this many days are compared. */
    public static final int DUPLICATE_WINDOW_DAYS = 7;

    private Notice[] notices = new Notice[20];
    private int noticeCount = 0;
    private int nextNumber = 1;

    private String[] seenRefs = new String[50];
    private int seenCount = 0;

    /** Adds a notice at the end of the array, giving it an ID if it has none. */
    public void add(Notice notice) {
        if (TextUtil.isBlank(notice.getId())) {
            notice.setId(newId());
        } else {
            rememberId(notice.getId());
        }
        if (noticeCount == notices.length) {
            grow();
        }
        notices[noticeCount] = notice;
        noticeCount++;
    }

    /**
     * Business rule 2: if the same notice is already in the inbox, the new copy
     * is merged into it (the old notice records the extra channel) instead of
     * being added again. Returns the notice that is now in the inbox.
     */
    public Notice addOrMerge(Notice incoming) {
        int index = findDuplicateIndex(incoming);
        if (index < 0) {
            add(incoming);
            return incoming;
        }
        Notice existing = notices[index];
        if (!existing.getSourceLabel().equalsIgnoreCase(incoming.getSourceLabel())) {
            existing.addConfirmation(incoming.getSourceLabel());
        }
        return existing;
    }

    /** Returns the index of a notice that says the same thing, or -1. */
    public int findDuplicateIndex(Notice incoming) {
        String incomingText = incoming.getTitle() + " " + incoming.getBody();
        for (int i = 0; i < noticeCount; i++) {
            Notice existing = notices[i];
            long days = Math.abs(ChronoUnit.DAYS.between(existing.getReceivedAt(), incoming.getReceivedAt()));
            if (days > DUPLICATE_WINDOW_DAYS) {
                continue;
            }
            double score = TextUtil.similarity(existing.getTitle() + " " + existing.getBody(), incomingText);
            if (score >= DUPLICATE_THRESHOLD) {
                return i;
            }
        }
        return -1;
    }

    /** Deletes a notice by ID, shifting the later notices one place left. */
    public Notice remove(String id) throws RecordNotFoundException {
        int index = indexOf(id);
        if (index < 0) {
            throw new RecordNotFoundException("There is no notice with ID \"" + id + "\".");
        }
        Notice removed = notices[index];
        for (int i = index; i < noticeCount - 1; i++) {
            notices[i] = notices[i + 1];
        }
        notices[noticeCount - 1] = null;
        noticeCount--;
        return removed;
    }

    /** Finds a notice by ID (not case-sensitive). */
    public Notice findById(String id) throws RecordNotFoundException {
        int index = indexOf(id);
        if (index < 0) {
            throw new RecordNotFoundException("There is no notice with ID \"" + id + "\".");
        }
        return notices[index];
    }

    /** Searches every notice for a keyword (sorted by priority). */
    public Notice[] search(String keyword) {
        return search(keyword, "");
    }

    /** Overloaded search: keyword plus one category, e.g. "WIX1002" in EXAM. */
    public Notice[] search(String keyword, String category) {
        return filter("", category, false, keyword, LocalDateTime.now());
    }

    /**
     * Returns the notices that match every filter, highest priority first.
     * An empty channel, category or keyword means "any".
     */
    public Notice[] filter(String channel, String category, boolean unreadOnly, String keyword, LocalDateTime now) {
        Notice[] matches = new Notice[noticeCount];
        int count = 0;
        for (int i = 0; i < noticeCount; i++) {
            Notice notice = notices[i];
            if (!TextUtil.isBlank(channel) && !notice.getChannel().equalsIgnoreCase(channel)) {
                continue;
            }
            if (!TextUtil.isBlank(category) && !notice.getCategory().equalsIgnoreCase(category)) {
                continue;
            }
            if (unreadOnly && notice.isRead()) {
                continue;
            }
            if (!notice.matchesKeyword(keyword)) {
                continue;
            }
            matches[count] = notice;
            count++;
        }
        Notice[] result = new Notice[count];
        for (int i = 0; i < count; i++) {
            result[i] = matches[i];
        }
        sortByPriority(result, now);
        return result;
    }

    /** Selection sort: highest priority first; newer notices first when priorities are equal. */
    public static void sortByPriority(Notice[] list, LocalDateTime now) {
        for (int i = 0; i < list.length - 1; i++) {
            int best = i;
            for (int j = i + 1; j < list.length; j++) {
                if (comesBefore(list[j], list[best], now)) {
                    best = j;
                }
            }
            if (best != i) {
                Notice temp = list[i];
                list[i] = list[best];
                list[best] = temp;
            }
        }
    }

    /** True when notice a should be shown above notice b. */
    private static boolean comesBefore(Notice a, Notice b, LocalDateTime now) {
        int rankA = a.getPriorityRank(now);
        int rankB = b.getPriorityRank(now);
        if (rankA != rankB) {
            return rankA > rankB;
        }
        return a.getReceivedAt().isAfter(b.getReceivedAt());
    }

    /** Counts notices the student has not opened yet. */
    public int countUnread() {
        int count = 0;
        for (int i = 0; i < noticeCount; i++) {
            if (!notices[i].isRead()) {
                count++;
            }
        }
        return count;
    }

    public int getCount() {
        return noticeCount;
    }

    /** Returns the notice stored at index (0 to getCount()-1). */
    public Notice get(int index) {
        return notices[index];
    }

    // ===================== source IDs already imported =====================

    /** True when a message with this source ID was imported before. */
    public boolean isSeen(String sourceRef) {
        if (TextUtil.isBlank(sourceRef)) {
            return false;
        }
        return TextUtil.indexOf(seenRefs, seenCount, sourceRef) >= 0;
    }

    /** Remembers that a message with this source ID has been imported. */
    public void markSeen(String sourceRef) {
        if (TextUtil.isBlank(sourceRef) || isSeen(sourceRef)) {
            return;
        }
        if (seenCount == seenRefs.length) {
            String[] bigger = new String[seenRefs.length * 2];
            for (int i = 0; i < seenCount; i++) {
                bigger[i] = seenRefs[i];
            }
            seenRefs = bigger;
        }
        seenRefs[seenCount] = sourceRef;
        seenCount++;
    }

    public int getSeenCount() {
        return seenCount;
    }

    public String getSeenRef(int index) {
        return seenRefs[index];
    }

    // ===================== helpers =====================

    /** Linear search for an ID; returns its index or -1. */
    private int indexOf(String id) {
        if (id == null) {
            return -1;
        }
        String wanted = id.trim();
        for (int i = 0; i < noticeCount; i++) {
            if (notices[i].getId().equalsIgnoreCase(wanted)) {
                return i;
            }
        }
        return -1;
    }

    /** Doubles the array when it is full: a new bigger array, then copy with a loop. */
    private void grow() {
        Notice[] bigger = new Notice[notices.length * 2];
        for (int i = 0; i < noticeCount; i++) {
            bigger[i] = notices[i];
        }
        notices = bigger;
    }

    /** Creates the next ID: N0001, N0002, ... */
    private String newId() {
        String id = String.format("N%04d", nextNumber);
        nextNumber++;
        return id;
    }

    /** After loading, makes sure new IDs continue after the highest loaded ID. */
    private void rememberId(String id) {
        if (id.length() > 1 && Character.toUpperCase(id.charAt(0)) == 'N') {
            try {
                int number = Integer.parseInt(id.substring(1));
                if (number >= nextNumber) {
                    nextNumber = number + 1;
                }
            } catch (NumberFormatException e) {
                // not one of our numbered IDs: nothing to remember
            }
        }
    }
}
