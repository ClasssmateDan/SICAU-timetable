package com.dan.qrbatch.network;

import java.util.concurrent.atomic.AtomicInteger;

public final class RescanTransport {
    public static ChaoxingClient create(AtomicInteger requests, String... responses) {
        return new ChaoxingClient((method, address, values, cookies) -> {
            int request = requests.getAndIncrement();
            if (request >= responses.length) throw new AssertionError("Unexpected extra submission");
            return new ChaoxingClient.Response(200, responses[request], null);
        });
    }
}
