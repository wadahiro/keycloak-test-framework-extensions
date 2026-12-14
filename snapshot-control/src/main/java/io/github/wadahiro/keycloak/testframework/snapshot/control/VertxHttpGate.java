package io.github.wadahiro.keycloak.testframework.snapshot.control;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicBoolean;

/** Holds HTTP requests of a running Quarkus application at the gate: each one enters before it runs and leaves when it ends. */
public final class VertxHttpGate {
    private VertxHttpGate() { }

    /** Adds a first-in-line Vert.x route to the application's router; the application is a {@code RunningQuarkusApplication}. */
    public static void install(Object application, GateOps gate) throws Exception {
        ClassLoader appLoader = (ClassLoader) application.getClass().getMethod("getClassLoader").invoke(application);
        installRoute(application, appLoader, gate);
    }

    private static void installRoute(Object application, ClassLoader appLoader, GateOps gate) throws Exception {
        Class<?> routerClass = appLoader.loadClass("io.vertx.ext.web.Router");
        Class<?> routeClass = appLoader.loadClass("io.vertx.ext.web.Route");
        Class<?> contextClass = appLoader.loadClass("io.vertx.ext.web.RoutingContext");
        Class<?> handlerClass = appLoader.loadClass("io.vertx.core.Handler");
        Object router = application.getClass().getMethod("instance", Class.class, java.lang.annotation.Annotation[].class)
                .invoke(application, routerClass, new java.lang.annotation.Annotation[0]);
        Object route = routerClass.getMethod("route").invoke(router);
        routeClass.getMethod("order", int.class).invoke(route, Integer.MIN_VALUE);
        InvocationHandler gateRequests = (proxy, method, args) -> {
            if (!method.getName().equals("handle") || args == null || args.length != 1) return null;
            Object context = args[0];
            gate.enter();
            AtomicBoolean released = new AtomicBoolean();
            try {
                Object endHandler = Proxy.newProxyInstance(appLoader, new Class<?>[] {handlerClass},
                        (endProxy, endMethod, endArgs) -> {
                            if (endMethod.getName().equals("handle") && released.compareAndSet(false, true)) gate.leave();
                            return null;
                        });
                contextClass.getMethod("addEndHandler", handlerClass).invoke(context, endHandler);
                contextClass.getMethod("next").invoke(context);
            } catch (Exception | Error failure) {
                if (released.compareAndSet(false, true)) gate.leave();
                throw failure;
            }
            return null;
        };
        Object routeHandler = Proxy.newProxyInstance(appLoader, new Class<?>[] {handlerClass}, gateRequests);
        routeClass.getMethod("handler", handlerClass).invoke(route, routeHandler);
    }
}
