/*
 * Licensed to the Apache Software Foundation (ASF) under one
 * or more contributor license agreements.  See the NOTICE file
 * distributed with this work for additional information
 * regarding copyright ownership.  The ASF licenses this file
 * to you under the Apache License, Version 2.0 (the
 * "License"); you may not use this file except in compliance
 * with the License.  You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing,
 * software distributed under the License is distributed on an
 * "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY
 * KIND, either express or implied.  See the License for the
 * specific language governing permissions and limitations
 * under the License.
 */
package org.apache.sling.jcr.base.internal.mount;

import javax.jcr.Item;
import javax.jcr.Node;
import javax.jcr.Property;
import javax.jcr.RepositoryException;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.apache.jackrabbit.api.JackrabbitNode;
import org.apache.jackrabbit.api.JackrabbitSession;

/**
 * The single-lookup {@code get*OrNull} methods of newer Jackrabbit APIs ({@code JackrabbitSession.getItemOrNull},
 * {@code JackrabbitNode.getNodeOrNull}, ...), looked up at runtime because this bundle compiles against an API that
 * predates them. Where the running API has them, the proxies forward to the serving side's own implementation
 * (one repository lookup) instead of an exists-then-get pair.
 *
 * <p>A method can be in the running API and still be missing from a target whose class was compiled against an
 * older API: calling it throws {@link AbstractMethodError}. Such a target is treated like one of an API without the
 * method, and the (method, class) pair is remembered so that the error is not provoked again.
 */
final class JackrabbitMethods {

    /** Returned by {@link #onSession} and {@link #onNode} when the method is not available for the target. */
    static final Object UNAVAILABLE = new Object();

    /** Per target class, the methods found to be abstract in it. */
    private static final ClassValue<Set<MethodHandle>> ABSTRACT_METHODS = new ClassValue<Set<MethodHandle>>() {
        @Override
        protected Set<MethodHandle> computeValue(Class<?> type) {
            return ConcurrentHashMap.newKeySet();
        }
    };

    static final MethodHandle SESSION_GET_ITEM_OR_NULL = find(JackrabbitSession.class, "getItemOrNull", Item.class);
    static final MethodHandle SESSION_GET_NODE_OR_NULL = find(JackrabbitSession.class, "getNodeOrNull", Node.class);
    static final MethodHandle SESSION_GET_PROPERTY_OR_NULL =
            find(JackrabbitSession.class, "getPropertyOrNull", Property.class);
    // JackrabbitNode.getNodeOrNull returns a JackrabbitNode
    static final MethodHandle NODE_GET_NODE_OR_NULL =
            find(JackrabbitNode.class, "getNodeOrNull", JackrabbitNode.class, Node.class);
    static final MethodHandle NODE_GET_PROPERTY_OR_NULL =
            find(JackrabbitNode.class, "getPropertyOrNull", Property.class);
    static final MethodHandle NODE_GET_ESTIMATED_DESCENDANT_NODE_COUNT =
            findNoArg(JackrabbitNode.class, "getEstimatedDescendantNodeCount", long.class);

    private JackrabbitMethods() {}

    /** A {@code (Object, String)Object} handle for {@code type.name(String)}, {@code null} if there is none. */
    static MethodHandle find(Class<?> type, String name, Class<?>... returnTypes) {
        for (Class<?> rt : returnTypes) {
            try {
                return MethodHandles.publicLookup()
                        .findVirtual(type, name, MethodType.methodType(rt, String.class))
                        .asType(MethodType.methodType(Object.class, Object.class, String.class));
            } catch (ReflectiveOperationException | LinkageError e) {
                // not in the running API with this signature
            }
        }
        return null;
    }

    /** A {@code (Object)Object} handle for {@code type.name()}, {@code null} if there is none. */
    static MethodHandle findNoArg(Class<?> type, String name, Class<?> returnType) {
        try {
            return MethodHandles.publicLookup()
                    .findVirtual(type, name, MethodType.methodType(returnType))
                    .asType(MethodType.methodType(Object.class, Object.class));
        } catch (ReflectiveOperationException | LinkageError e) {
            // not in the running API with this signature
            return null;
        }
    }

    /**
     * Calls {@code method}, a {@code JackrabbitSession} method, on {@code session}; {@link #UNAVAILABLE} when the
     * running API lacks it or the session is not a {@code JackrabbitSession}.
     */
    static Object onSession(MethodHandle method, Object session, String path) throws RepositoryException {
        return method != null && session instanceof JackrabbitSession ? call(method, session, path) : UNAVAILABLE;
    }

    /** As {@link #onSession}, for a {@code JackrabbitNode} method. */
    static Object onNode(MethodHandle method, Object node, String path) throws RepositoryException {
        return method != null && node instanceof JackrabbitNode ? call(method, node, path) : UNAVAILABLE;
    }

    /** As {@link #onNode(MethodHandle, Object, String)}, for a no-argument {@code JackrabbitNode} method. */
    static Object onNode(MethodHandle method, Object node) throws RepositoryException {
        return method != null && node instanceof JackrabbitNode ? call(method, node) : UNAVAILABLE;
    }

    private static Object call(MethodHandle method, Object target, String path) throws RepositoryException {
        Set<MethodHandle> abstractMethods = ABSTRACT_METHODS.get(target.getClass());
        if (abstractMethods.contains(method)) {
            return UNAVAILABLE;
        }
        try {
            return method.invokeExact(target, path);
        } catch (AbstractMethodError e) {
            // the target's class was compiled against an API without the method
            abstractMethods.add(method);
            return UNAVAILABLE;
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    private static Object call(MethodHandle method, Object target) throws RepositoryException {
        Set<MethodHandle> abstractMethods = ABSTRACT_METHODS.get(target.getClass());
        if (abstractMethods.contains(method)) {
            return UNAVAILABLE;
        }
        try {
            return method.invokeExact(target);
        } catch (AbstractMethodError e) {
            // the target's class was compiled against an API without the method
            abstractMethods.add(method);
            return UNAVAILABLE;
        } catch (Throwable t) {
            throw rethrow(t);
        }
    }

    private static RepositoryException rethrow(Throwable t) {
        if (t instanceof RepositoryException) {
            return (RepositoryException) t;
        }
        if (t instanceof RuntimeException) {
            throw (RuntimeException) t;
        }
        if (t instanceof Error) {
            throw (Error) t;
        }
        return new RepositoryException(t);
    }
}
