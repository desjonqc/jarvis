package com.cegesoft.jarvis.webapi.contexts.christmas;

import com.cegesoft.jarvis.Jarvis;
import com.cegesoft.jarvis.webapi.APIContext;
import com.sun.net.httpserver.HttpExchange;

import java.io.IOException;

public class ChristmasStopRequest extends APIContext {
    public ChristmasStopRequest() {
        super("/christmas/stop");
    }

    @Override
    protected void handleRequest(HttpExchange exchange) throws IOException {
        if (!requireMethod(exchange, "POST"))
            return;
        Jarvis.getChristmasManager().stop();
        send(exchange, ChristmasStatusRequest.describe(), 200);
    }
}
