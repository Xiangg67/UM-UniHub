package unihub.ai;

/**
 * The team AI relay that UniHub uses when config.txt has no AI key of its own,
 * so anyone who downloads UniHub (teammates, the lecturer) gets working AI
 * with no setup.
 *
 * The relay (https://github.com/Xiangg67/unihub-ai-relay) runs on Vercel and
 * holds the real ILMU key in its own settings; the key is never in this repo.
 * TEAM_PASS below is not a secret: it only lets UniHub through the relay,
 * which limits every request (allowed models, reply length, a daily cap for
 * everyone, a cap per network, and an expiry date).
 *
 * A real ai_api_key in config.txt always wins over the relay.
 */
public final class SharedAi {

    /** The relay's chat completions endpoint. */
    public static final String RELAY_URL = "https://unihub-ai-relay.vercel.app/api/ai";

    /** Sent as "Authorization: Bearer ..."; must match TEAM_PASSWORD in the relay's Vercel settings. */
    public static final String TEAM_PASS = "wFKT6pyMZM1bIksm3VAluU1d";

    /** Text model; must be in the relay's ALLOWED_MODELS. */
    public static final String MODEL = "ilmu-mini-v3.3";

    /** Model for screenshots; must be in the relay's ALLOWED_MODELS. */
    public static final String VISION_MODEL = "ilmu-vision-v1.3";

    /**
     * Vercel refuses request bodies over 4.5 MB. Pictures bigger than this
     * (as sent, in bytes) are stopped in UniHub with a clear message instead.
     */
    public static final int MAX_REQUEST_BYTES = 4400000;

    private SharedAi() {
    }
}
