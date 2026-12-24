package com.cegesoft.jarvis.webapi.contexts.christmas;

import com.cegesoft.jarvis.Jarvis;
import com.cegesoft.jarvis.christmas.ChristmasShow;
import com.cegesoft.jarvis.webapi.APIContext;
import com.sun.net.httpserver.HttpExchange;
import org.json.simple.JSONArray;
import org.json.simple.JSONObject;

import java.io.IOException;

/**
 * The show in progress (null if there is none).
 */
public class ChristmasStatusRequest extends APIContext {
    public ChristmasStatusRequest() {
        super("/christmas/status");
    }

    @Override
    protected void handleRequest(HttpExchange exchange) throws IOException {
        send(exchange, describe(), 200);
    }

    @SuppressWarnings("unchecked")
    static JSONObject describe() {
        JSONObject json = new JSONObject();
        json.put("show", describe(Jarvis.getChristmasManager().getShow()));
        return json;
    }

    @SuppressWarnings("unchecked")
    private static JSONObject describe(ChristmasShow show) {
        if (show == null)
            return null;
        JSONArray modules = new JSONArray();
        modules.addAll(show.getLampIds());
        JSONObject json = new JSONObject();
        json.put("animation", show.getAnimation().name());
        json.put("modules", modules);
        json.put("startedAt", show.getStartedAt());
        json.put("endsAt", show.getEndsAt());
        json.put("stepMs", show.getTempo().stepMs());
        json.put("restoring", show.isRestoring());
        return json;
    }
}
