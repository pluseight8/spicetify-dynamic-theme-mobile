package app.spicetify.extension.spotify.theme;

import android.util.Log;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Observable revision stored in Spotify's own Compose snapshot runtime.
 * All names are derived from checked DEX structure at patch time, not guessed obfuscated names.
 * Reading inside a composition registers its scope; changing the revision invalidates subscribers.
 */
final class LiveComposeSignal {
    private static volatile Signal signal;
    private static boolean attempted;
    private static int revision;

    private LiveComposeSignal() {}

    // Replaced by the Morphe patch only if every required member is identified unambiguously.
    static String binding() { return ""; }

    static synchronized void install() {
        if (attempted) return;
        attempted = true;
        String config = binding();
        if (config.isEmpty()) {
            Log.i("DefaultDynamic", "Compose snapshot binding unavailable; new palette reads still work");
            return;
        }
        try {
            String[] parts = config.split("\\|", -1);
            if (parts.length != 6) throw new IllegalArgumentException("Invalid snapshot binding");
            ClassLoader loader = LiveComposeSignal.class.getClassLoader();
            Class<?> type = resolve(parts[0], loader);
            Class<?> policy = resolve(parts[1], loader);
            Class<?> owner = resolve(parts[2], loader);
            Field singleton = owner.getDeclaredField(parts[3]);
            singleton.setAccessible(true);
            Object instance = singleton.get(null);
            if (!policy.isInstance(instance)) throw new IllegalStateException("Mutation policy type changed");
            Constructor<?> constructor = type.getDeclaredConstructor(Object.class, policy);
            constructor.setAccessible(true);
            Object state = constructor.newInstance(Integer.valueOf(revision), instance);
            Method read = type.getDeclaredMethod(parts[4]);
            Method write = type.getDeclaredMethod(parts[5], Object.class);
            read.setAccessible(true);
            write.setAccessible(true);
            if (!Integer.valueOf(revision).equals(read.invoke(state))) throw new IllegalStateException("State read mismatch");
            write.invoke(state, Integer.valueOf(++revision));
            if (!Integer.valueOf(revision).equals(read.invoke(state))) throw new IllegalStateException("State write mismatch");
            signal = new Signal(state, read, write);
            Log.i("DefaultDynamic", "Compose observable palette revision initialized");
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            Log.w("DefaultDynamic", "Compose observable revision disabled", error);
        }
    }

    private static Class<?> resolve(String descriptor, ClassLoader loader) throws ClassNotFoundException {
        if (!descriptor.startsWith("L") || !descriptor.endsWith(";")) throw new ClassNotFoundException(descriptor);
        return Class.forName(descriptor.substring(1, descriptor.length() - 1).replace('/', '.'), false, loader);
    }

    static void read() {
        Signal current = signal;
        if (current == null) return;
        try {
            current.read.invoke(current.state);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            // A read can be in a snapshot that predates startup. Do not crash the host.
            if (signal == current) signal = null;
            Log.w("DefaultDynamic", "Compose state read failed; using ordinary palette hooks", error);
        }
    }

    static synchronized void changed() {
        Signal current = signal;
        if (current == null) return;
        try {
            current.write.invoke(current.state, Integer.valueOf(++revision));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError error) {
            signal = null;
            Log.w("DefaultDynamic", "Compose state update failed", error);
        }
    }

    private static final class Signal {
        final Object state;
        final Method read, write;
        Signal(Object state, Method read, Method write) {
            this.state = state; this.read = read; this.write = write;
        }
    }
}
