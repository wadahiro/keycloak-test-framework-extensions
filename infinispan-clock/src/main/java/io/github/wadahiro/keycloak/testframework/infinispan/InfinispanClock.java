package io.github.wadahiro.keycloak.testframework.infinispan;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.time.Instant;
import java.util.Set;

/**
 * Makes the embedded Infinispan of a running Keycloak follow {@code org.keycloak.common.util.Time}, so that cache
 * lifespans and idle times pass together with Keycloak's own clock. Reached by reflection, so it has no dependencies.
 *
 * <p>Infinispan's {@code TimeService} is replaced by a proxy that shifts only the wall clock; the monotonic time that
 * lock and remote-call timeouts use is left alone. A negative offset does not reach the caches. At offset zero the proxy behaves like the original, so it is
 * installed once and never removed. The session caches, cache stores and remote Infinispan servers keep real time.
 */
public final class InfinispanClock {
    private static final String[] SESSION_CACHES = {"sessions", "clientSessions", "offlineSessions", "offlineClientSessions"};

    private InfinispanClock() { }

    /**
     * Call this before changing Keycloak's offset to {@code targetSeconds}. It installs the clock for a positive
     * offset, and, when the offset is about to decrease, removes the entries that have expired so that they cannot
     * come back.
     *
     * @param loader the class loader of the Keycloak application
     * @param sessionFactory the {@code KeycloakSessionFactory}
     */
    public static void prepare(ClassLoader loader, Object sessionFactory, int targetSeconds) throws Exception {
        try {
            follow(loader, sessionFactory, targetSeconds);
        } catch (InvocationTargetException failure) {
            throw new IllegalStateException("Unable to move Infinispan's clock: " + failure.getCause(), failure.getCause());
        }
    }

    private static void follow(ClassLoader loader, Object sessionFactory, int targetSeconds) throws Exception {
        Object manager = cacheManager(loader, sessionFactory);
        if (manager == null) {
            System.err.println("No embedded Infinispan cache manager: only Keycloak's own clock is moved");
            return;
        }
        if (targetSeconds > 0) install(loader, manager);
        int current = (Integer) loader.loadClass("org.keycloak.common.util.Time").getMethod("getOffset").invoke(null);
        if (Math.max(0, targetSeconds) < Math.max(0, current)) purgeExpired(loader, manager);
    }

    private static Object cacheManager(ClassLoader loader, Object sessionFactory) throws Exception {
        Class<?> factoryClass = loader.loadClass("org.keycloak.models.KeycloakSessionFactory");
        Class<?> sessionClass = loader.loadClass("org.keycloak.models.KeycloakSession");
        Class<?> providerClass = loader.loadClass("org.keycloak.connections.infinispan.InfinispanConnectionProvider");
        Object session = factoryClass.getMethod("create").invoke(sessionFactory);
        try {
            Object provider = sessionClass.getMethod("getProvider", Class.class).invoke(session, providerClass);
            if (provider == null) return null;
            Object cache = providerClass.getMethod("getCache", String.class).invoke(provider, "actionTokens");
            return loader.loadClass("org.infinispan.Cache").getMethod("getCacheManager").invoke(cache);
        } finally {
            sessionClass.getMethod("close").invoke(session);
        }
    }

    private static void install(ClassLoader loader, Object manager) throws Exception {
        Object registry = field(manager, "globalComponentRegistry");
        Class<?> timeService = loader.loadClass("org.infinispan.commons.time.TimeService");
        Class<?> basicClass = loader.loadClass("org.infinispan.factories.impl.BasicComponentRegistry");
        Class<?> refClass = loader.loadClass("org.infinispan.factories.impl.ComponentRef");
        Object basic = registry.getClass().getMethod("getComponent", Class.class).invoke(registry, basicClass);
        Object ref = basicClass.getMethod("getComponent", Class.class).invoke(basic, timeService);
        Object current = refClass.getMethod("running").invoke(ref);

        Object shifted = current;
        if (!isShifted(current)) {
            // Keycloak's own shifted service is in place (useKeycloakTimeService, or the Framework's TimeOffSet):
            // wrapping it would apply the offset twice.
            if (current.getClass().getName().startsWith("org.keycloak.")) return;
            shifted = Proxy.newProxyInstance(timeService.getClassLoader(), new Class<?>[]{timeService},
                    new ShiftedWallClock(current, loader.loadClass("org.keycloak.common.util.Time").getMethod("getOffset")));
            replaceMethod(basicClass).invoke(basic, timeService.getName(), shifted, false);
        } else if ((Boolean) field(Proxy.getInvocationHandler(current), "wired")) {
            return;
        }
        // Re-injects the components that hold the service. Repeated if an earlier attempt did not get through.
        registry.getClass().getMethod("rewire").invoke(registry);
        registry.getClass().getMethod("rewireNamedRegistries").invoke(registry);
        Object handler = Proxy.getInvocationHandler(shifted);
        keepSessionCachesOnRealTime(loader, manager, timeService, basicClass, field(handler, "original"));
        Field wired = handler.getClass().getDeclaredField("wired");
        wired.setAccessible(true);
        wired.set(handler, true);
    }

    /**
     * Keycloak judges the expiry of sessions with its own clock, so their caches do not need the offset. They must not
     * get it either: before Keycloak 26 sessions only live there, and moving the clock forward and back would remove the
     * sessions that admin clients are using.
     */
    private static void keepSessionCachesOnRealTime(ClassLoader loader, Object manager, Class<?> timeService,
                                                    Class<?> basicClass, Object original) throws Exception {
        Class<?> managerClass = loader.loadClass("org.infinispan.manager.EmbeddedCacheManager");
        Method getCache = managerClass.getMethod("getCache", String.class, boolean.class);
        Method replace = replaceMethod(basicClass);
        // A wrapper again: Infinispan refuses the original here, because its class is annotated as global.
        Object realTime = Proxy.newProxyInstance(timeService.getClassLoader(), new Class<?>[]{timeService},
                (proxy, method, args) -> delegate(original, proxy, method, args));
        for (String name : SESSION_CACHES) {
            Object cache = getCache.invoke(manager, name, false);
            if (cache == null) continue;
            Object registry = componentRegistry(loader, cache);
            Object basic = registry.getClass().getMethod("getComponent", Class.class).invoke(registry, basicClass);
            replace.invoke(basic, timeService.getName(), realTime, false);
            registry.getClass().getMethod("rewire").invoke(registry);
        }
    }

    private static Object componentRegistry(ClassLoader loader, Object cache) throws Exception {
        Object advanced = loader.loadClass("org.infinispan.Cache").getMethod("getAdvancedCache").invoke(cache);
        for (Method method : loader.loadClass("org.infinispan.factories.ComponentRegistry").getMethods()) {
            if (method.getName().equals("of") && method.getParameterCount() == 1) return method.invoke(null, advanced);
        }
        return loader.loadClass("org.infinispan.AdvancedCache").getMethod("getComponentRegistry").invoke(advanced);
    }

    private static Method replaceMethod(Class<?> basicClass) throws NoSuchMethodException {
        for (Method method : basicClass.getMethods()) {
            if (method.getName().equals("replaceComponent") && method.getParameterCount() == 3) return method;
        }
        throw new NoSuchMethodException("BasicComponentRegistry.replaceComponent");
    }

    /** Looks at the registry's component instead of remembering it: an embedded server can be restarted. */
    private static boolean isShifted(Object service) {
        return Proxy.isProxyClass(service.getClass())
                && Proxy.getInvocationHandler(service).getClass().getName().equals(ShiftedWallClock.class.getName());
    }

    private static void purgeExpired(ClassLoader loader, Object manager) throws Exception {
        Class<?> managerClass = loader.loadClass("org.infinispan.manager.EmbeddedCacheManager");
        Class<?> cacheClass = loader.loadClass("org.infinispan.Cache");
        Method advanced = cacheClass.getMethod("getAdvancedCache");
        Method expiration = loader.loadClass("org.infinispan.AdvancedCache").getMethod("getExpirationManager");
        Method process = loader.loadClass("org.infinispan.expiration.ExpirationManager").getMethod("processExpiration");
        Method getCache = managerClass.getMethod("getCache", String.class, boolean.class);
        for (Object name : (Set<?>) managerClass.getMethod("getCacheNames").invoke(manager)) {
            Object cache = getCache.invoke(manager, name, false);
            if (cache != null) process.invoke(expiration.invoke(advanced.invoke(cache)));
        }
    }

    private static Object field(Object target, String name) throws ReflectiveOperationException {
        for (Class<?> type = target.getClass(); type != null; type = type.getSuperclass()) {
            for (Field field : type.getDeclaredFields()) {
                if (field.getName().equals(name)) {
                    field.setAccessible(true);
                    return field.get(target);
                }
            }
        }
        throw new NoSuchFieldException(target.getClass().getName() + "." + name);
    }

    private static Object delegate(Object original, Object proxy, Method method, Object[] args) throws Throwable {
        switch (method.getName()) {
            case "hashCode": return System.identityHashCode(proxy);
            case "equals": return proxy == args[0];
            case "toString": return "TimeService wrapping " + original;
            default:
        }
        try {
            return method.invoke(original, args);
        } catch (InvocationTargetException failure) {
            throw failure.getCause();
        }
    }

    private static final class ShiftedWallClock implements InvocationHandler {
        private final Object original;
        private final Method offset;
        private volatile boolean wired;

        ShiftedWallClock(Object original, Method offset) {
            this.original = original;
            this.offset = offset;
        }

        @Override public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            Object value = delegate(original, proxy, method, args);
            // Only forward. With a negative offset here, admin calls on Keycloak 15.0.2 failed with 401 after returning to
            // real time, even with every cache kept on real time; which component reads this clock is not known.
            if (method.getName().equals("wallClockTime")) return (Long) value + 1000L * Math.max(0, (Integer) offset.invoke(null));
            if (method.getName().equals("instant")) return ((Instant) value).plusSeconds(Math.max(0, (Integer) offset.invoke(null)));
            return value;
        }
    }
}
