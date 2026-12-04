package com.dan.qrbatch;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.Intent;
import android.os.Looper;
import android.widget.Button;
import com.dan.qrbatch.core.Account;
import com.dan.qrbatch.core.ActivityContext;
import com.dan.qrbatch.network.RescanTransport;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.Implementation;
import org.robolectric.annotation.Implements;
import org.robolectric.util.ReflectionHelpers;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 28, instrumentedPackages = "com.dan.qrbatch",
        shadows = UncertainRescanTest.LocalStorage.class)
public final class UncertainRescanTest {
    @Implements(value = SessionStore.class, isInAndroidSdk = false)
    public static final class LocalStorage {
        @Implementation protected void save(SessionStore.Snapshot snapshot) { }
    }

    @Test public void explicitRescanRetriesPendingUntilSuccessAndSkipsCompleted() throws Exception {
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup();
        try {
            MainActivity page = controller.get();
            Button add = page.getWindow().getDecorView().findViewWithTag("add_account");
            waitFor(add::isEnabled);

            AtomicInteger requests = new AtomicInteger();
            ReflectionHelpers.setField(page, "client",
                    RescanTransport.create(requests, "success", "unknown", "expired", "success"));
            SessionStore.Snapshot snapshot = ReflectionHelpers.getField(page, "snapshot");
            Map<String, List<ActivityContext>> prepared = ReflectionHelpers.getField(page, "prepared");
            for (String uid : new String[]{"10001", "10002"}) {
                snapshot.accounts.add(new Account("19900000000", uid, uid, "-1", Collections.singletonMap("_uid", uid)));
                prepared.put(uid, Collections.singletonList(new ActivityContext("9001", "1", "101", "Synthetic")));
            }

            scan(page, add, "first");
            assertEquals(2, requests.get());
            assertTrue(snapshot.completed.contains("10001|9001"));
            assertTrue(snapshot.uncertain.contains("10002|9001"));

            scan(page, add, "second");
            assertEquals(3, requests.get());
            assertTrue(snapshot.uncertain.contains("10002|9001"));

            scan(page, add, "third");
            assertEquals(4, requests.get());
            assertTrue(snapshot.completed.contains("10002|9001"));
            assertFalse(snapshot.uncertain.contains("10002|9001"));

            scan(page, add, "fourth");
            assertEquals(4, requests.get());
        } finally {
            controller.pause().stop().destroy();
        }
    }

    private static void scan(MainActivity page, Button add, String token) throws InterruptedException {
        page.onActivityResult(501, Activity.RESULT_OK, new Intent().putExtra("qr_text", "id=9001&enc=" + token));
        waitFor(add::isEnabled);
    }

    private static void waitFor(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while (!condition.getAsBoolean() && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle();
            Thread.sleep(5);
        }
        assertTrue(condition.getAsBoolean());
    }
}
