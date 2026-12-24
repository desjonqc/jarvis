package com.cegesoft.jarvis.webapi.contexts.christmas;

import com.cegesoft.jarvis.Jarvis;
import com.cegesoft.jarvis.christmas.ChristmasManager;
import com.cegesoft.jarvis.christmas.ChristmasShow;
import com.cegesoft.jarvis.module.interfaces.IExternalActivator;
import com.cegesoft.jarvis.module.interfaces.IExternalModule;
import com.cegesoft.jarvis.webapi.APIContext;
import com.sun.net.httpserver.HttpExchange;
import org.json.simple.JSONArray;
import org.json.simple.JSONObject;

import java.io.IOException;

/**
 * The show in progress (null if there is none), and how many changes each lamp has left today.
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
        ChristmasManager manager = Jarvis.getChristmasManager();
        JSONObject changesLeft = new JSONObject();
        for (IExternalModule module : Jarvis.getModuleManager().getModules()) {
            if (module instanceof IExternalActivator activator)
                changesLeft.put(module.getId(), manager.getChangesLeft(activator));
        }
        JSONObject json = new JSONObject();
        json.put("changesLeft", changesLeft);
        json.put("show", describe(manager.getShow()));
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
