package unihub.model;

import unihub.exception.InvalidInputException;
import unihub.util.TextUtil;

/**
 * The student using UniHub (the only user role) and their watchlist.
 *
 * The watchlist is the list of WhatsApp/Telegram groups UniHub may capture.
 * Messages from any other chat are ignored and never stored (business rule 5),
 * so personal conversations stay private. It is kept in two parallel arrays
 * with one counter, instead of an ArrayList.
 */
public class StudentProfile {

    /** Watch a group name on both WhatsApp and Telegram. */
    public static final String ANY = "ANY";

    private String name = "Student";
    private String matricNo = "";

    private String[] watchApps = new String[10];
    private String[] watchNames = new String[10];
    private int watchCount = 0;

    /**
     * Adds a group to the watchlist.
     * @param app       WHATSAPP, TELEGRAM or ANY
     * @param groupName the group name, or part of it, as shown in the notification
     */
    public void addWatch(String app, String groupName) throws InvalidInputException {
        String cleanApp = TextUtil.safe(app).trim().toUpperCase();
        if (!cleanApp.equals(ChatNotice.WHATSAPP) && !cleanApp.equals(ChatNotice.TELEGRAM) && !cleanApp.equals(ANY)) {
            throw new InvalidInputException("App must be WHATSAPP, TELEGRAM or ANY.");
        }
        if (TextUtil.isBlank(groupName)) {
            throw new InvalidInputException("Please type the group name to watch.");
        }
        String cleanName = groupName.trim();
        if (cleanName.length() < 3) {
            throw new InvalidInputException("Group name is too short. Use at least 3 characters so other chats are not captured.");
        }
        for (int i = 0; i < watchCount; i++) {
            if (watchApps[i].equals(cleanApp) && watchNames[i].equalsIgnoreCase(cleanName)) {
                throw new InvalidInputException("\"" + cleanName + "\" is already on the watchlist.");
            }
        }
        if (watchCount == watchApps.length) {
            growWatchlist();
        }
        watchApps[watchCount] = cleanApp;
        watchNames[watchCount] = cleanName;
        watchCount++;
    }

    /** Removes the watchlist entry at index (0-based), shifting the rest left. */
    public void removeWatch(int index) throws InvalidInputException {
        if (index < 0 || index >= watchCount) {
            throw new InvalidInputException("There is no watchlist entry number " + (index + 1) + ".");
        }
        for (int i = index; i < watchCount - 1; i++) {
            watchApps[i] = watchApps[i + 1];
            watchNames[i] = watchNames[i + 1];
        }
        watchCount--;
        watchApps[watchCount] = null;
        watchNames[watchCount] = null;
    }

    /** Business rule 5: true only if this chat is on the watchlist. */
    public boolean isWatched(String app, String chatTitle) {
        for (int i = 0; i < watchCount; i++) {
            boolean appMatches = watchApps[i].equals(ANY) || watchApps[i].equalsIgnoreCase(app);
            if (appMatches && TextUtil.containsIgnoreCase(chatTitle, watchNames[i])) {
                return true;
            }
        }
        return false;
    }

    /** Doubles the size of both watchlist arrays. */
    private void growWatchlist() {
        String[] biggerApps = new String[watchApps.length * 2];
        String[] biggerNames = new String[watchNames.length * 2];
        for (int i = 0; i < watchCount; i++) {
            biggerApps[i] = watchApps[i];
            biggerNames[i] = watchNames[i];
        }
        watchApps = biggerApps;
        watchNames = biggerNames;
    }

    public int getWatchCount() {
        return watchCount;
    }

    public String getWatchApp(int index) {
        return watchApps[index];
    }

    public String getWatchName(int index) {
        return watchNames[index];
    }

    public String getName() {
        return name;
    }

    /** Sets the student's name; it cannot be empty. */
    public void setName(String name) throws InvalidInputException {
        if (TextUtil.isBlank(name)) {
            throw new InvalidInputException("Name cannot be empty.");
        }
        this.name = name.trim();
    }

    public String getMatricNo() {
        return matricNo;
    }

    /** Sets the matric number: letters and digits only, or empty. */
    public void setMatricNo(String matricNo) throws InvalidInputException {
        this.matricNo = cleanMatric(matricNo);
    }

    /**
     * Changes the name and matric number together. Both are checked first,
     * so if either one is invalid nothing changes.
     */
    public void update(String name, String matricNo) throws InvalidInputException {
        String clean = cleanMatric(matricNo);   // throws before anything is changed
        setName(name);
        this.matricNo = clean;
    }

    /** Checks a matric number and returns it trimmed and in capitals. */
    private static String cleanMatric(String matricNo) throws InvalidInputException {
        String clean = TextUtil.safe(matricNo).trim().toUpperCase();
        for (int i = 0; i < clean.length(); i++) {
            if (!Character.isLetterOrDigit(clean.charAt(i))) {
                throw new InvalidInputException("Matric number can only contain letters and digits.");
            }
        }
        return clean;
    }
}
