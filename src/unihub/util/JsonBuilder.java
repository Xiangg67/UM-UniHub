package unihub.util;

/**
 * Builds one JSON object step by step for the web GUI, for example:
 * new JsonBuilder().add("id", "N0001").add("read", true).build()
 * gives {"id":"N0001","read":true}. Text values are escaped with JsonUtil.
 */
public class JsonBuilder {

    private final StringBuilder sb = new StringBuilder("{");
    private boolean first = true;

    /** Adds a text field. */
    public JsonBuilder add(String name, String value) {
        key(name);
        sb.append(JsonUtil.quote(TextUtil.safe(value)));
        return this;
    }

    /** Adds a whole-number field. */
    public JsonBuilder add(String name, int value) {
        key(name);
        sb.append(value);
        return this;
    }

    /** Adds a true/false field. */
    public JsonBuilder add(String name, boolean value) {
        key(name);
        sb.append(value);
        return this;
    }

    /** Adds a field whose value is already JSON (an object or an array). */
    public JsonBuilder addRaw(String name, String json) {
        key(name);
        sb.append(json == null ? "null" : json);
        return this;
    }

    /** Returns the finished JSON object. */
    public String build() {
        return sb.toString() + "}";
    }

    /** Joins the first count JSON values into a JSON array. */
    public static String array(String[] items, int count) {
        StringBuilder out = new StringBuilder("[");
        for (int i = 0; i < count; i++) {
            if (i > 0) {
                out.append(',');
            }
            out.append(items[i]);
        }
        return out.append(']').toString();
    }

    /** Writes the field name and the comma before it. */
    private void key(String name) {
        if (!first) {
            sb.append(',');
        }
        first = false;
        sb.append(JsonUtil.quote(name)).append(':');
    }
}
