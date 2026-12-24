package com.cegesoft.jarvis.webapi.contexts.christmas;

import com.cegesoft.jarvis.Jarvis;
import com.cegesoft.jarvis.christmas.Animation;
import com.cegesoft.jarvis.christmas.ChristmasManager;
import com.cegesoft.jarvis.webapi.APIContext;
import com.sun.net.httpserver.HttpExchange;
import org.json.simple.JSONArray;
import org.json.simple.JSONObject;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Body : {"animation": "WAVE", "modules": ["2", "4"], "minutes": 30}
 */
public class ChristmasStartRequest extends APIContext {
    public ChristmasStartRequest() {
        super("/christmas/start");
    }

    @Override
    protected void handleRequest(HttpExchange exchange) throws IOException {
        if (!requireMethod(exchange, "POST"))
            return;
        JSONObject body = readJsonObject(exchange);
        if (body == null || !(body.get("animation") instanceof String name) || !(body.get("modules") instanceof JSONArray modules)
                || !(body.get("minutes") instanceof Long minutes)
                || minutes < ChristmasManager.MIN_DURATION_MIN || minutes > ChristmasManager.MAX_DURATION_MIN) {
            send(exchange, BAD_REQUEST_ERROR, 400);
            return;
        }
        Animation animation;
        try {
            animation = Animation.valueOf(name);
        } catch (IllegalArgumentException e) {
            send(exchange, BAD_REQUEST_ERROR, 400);
            return;
        }
        List<String> ids = new ArrayList<>();
        for (Object id : modules)
            ids.add(String.valueOf(id));
        try {
            Jarvis.getChristmasManager().start(animation, ids, minutes.intValue());
        } catch (ChristmasManager.RefusedException e) {
            send(exchange, error(e.getMessage()), 409);
            return;
        }
        send(exchange, ChristmasStatusRequest.describe(), 200);
    }
}
