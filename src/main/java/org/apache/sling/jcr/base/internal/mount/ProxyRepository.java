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

import javax.jcr.Credentials;
import javax.jcr.LoginException;
import javax.jcr.NoSuchWorkspaceException;
import javax.jcr.Repository;
import javax.jcr.RepositoryException;
import javax.jcr.Session;
import javax.jcr.SimpleCredentials;
import javax.jcr.Value;

import java.lang.ref.WeakReference;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.apache.jackrabbit.api.JackrabbitRepository;
import org.apache.jackrabbit.api.JackrabbitSession;
import org.apache.sling.jcr.base.spi.RepositoryMount;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ProxyRepository<T extends Repository> implements Repository {
    private static final Logger LOG = LoggerFactory.getLogger(ProxyRepository.class);

    /**
     * The mount whose failing {@code appliesTo} was last logged at WARN. A proxy repository is created per
     * lookup, so this is kept across instances: a mount that fails on every login logs one stack trace at WARN,
     * the others at DEBUG.
     */
    private static volatile WeakReference<Object> warnedMount = new WeakReference<>(null);

    public final T jcr;
    final T mount;
    final Set<String> mountPoints;

    public ProxyRepository(T jcr, T mount, Set<String> mountPoint) {
        this.jcr = jcr;
        this.mount = mount;
        this.mountPoints = new HashSet<>(mountPoint);
    }

    @Override
    public String[] getDescriptorKeys() {
        return jcr.getDescriptorKeys();
    }

    @Override
    public boolean isStandardDescriptor(String key) {
        return jcr.isStandardDescriptor(key);
    }

    @Override
    public boolean isSingleValueDescriptor(String key) {
        return jcr.isSingleValueDescriptor(key);
    }

    @Override
    public Value getDescriptorValue(String key) {
        return jcr.getDescriptorValue(key);
    }

    @Override
    public Value[] getDescriptorValues(String key) {
        return jcr.getDescriptorValues(key);
    }

    @Override
    public String getDescriptor(String key) {
        return jcr.getDescriptor(key);
    }

    @Override
    public Session login(Credentials credentials, String workspaceName)
            throws LoginException, NoSuchWorkspaceException, RepositoryException {
        Session jcrSession = jcr.login(credentials, workspaceName);
        try {
            if (!appliesTo(jcrSession)) {
                return jcrSession;
            }

            Session mountSession;
            if (mount instanceof JackrabbitRepository) {
                Map<String, Object> attributes = new HashMap<>();
                attributes.put(RepositoryMount.PARENT_SESSION_KEY, jcrSession);
                mountSession = ((JackrabbitRepository) mount).login(credentials, workspaceName, attributes);
            } else {
                mountSession = mount.login(credentials, workspaceName);
            }
            return jcrSession instanceof JackrabbitSession
                    ? new ProxyJackrabbitSession(this, (JackrabbitSession) jcrSession, mountSession, this.mountPoints)
                    : new ProxySession<>(this, jcrSession, mountSession, this.mountPoints);
        } catch (RepositoryException | RuntimeException | Error e) {
            logout(jcrSession, e);
            throw e;
        }
    }

    @Override
    public Session login(Credentials credentials) throws LoginException, RepositoryException {
        return login(credentials, null);
    }

    @Override
    public Session login(String workspaceName) throws LoginException, NoSuchWorkspaceException, RepositoryException {
        return login(null, workspaceName);
    }

    @Override
    public Session login() throws LoginException, RepositoryException {
        return login(null, null);
    }

    public Session wrap(Session session) throws RepositoryException {
        if (session instanceof ProxySession) {
            return session;
        }
        // the caller hands the session over: it is logged out if it cannot be returned
        try {
            if (!appliesTo(session)) {
                return session;
            }

            Map<String, Object> attributes = new HashMap<>();
            attributes.put(RepositoryMount.PARENT_SESSION_KEY, session);
            Session mountSession = ((JackrabbitRepository) mount)
                    .login(
                            new SimpleCredentials(session.getUserID(), new char[0]),
                            session.getWorkspace().getName(),
                            attributes);

            return session instanceof JackrabbitSession
                    ? new ProxyJackrabbitSession(this, (JackrabbitSession) session, mountSession, this.mountPoints)
                    : new ProxySession<>(this, session, mountSession, this.mountPoints);
        } catch (RepositoryException | RuntimeException | Error e) {
            logout(session, e);
            throw e;
        }
    }

    /**
     * Whether the mount wants {@code session}, a session just created by the underlying repository. A mount
     * that is not a {@link RepositoryMount}, or does not say otherwise, applies to every session.
     */
    boolean appliesTo(Session session) {
        if (!(mount instanceof RepositoryMount)) {
            return true;
        }
        try {
            return ((RepositoryMount) mount).appliesTo(session);
        } catch (RuntimeException e) {
            if (warnedMount.get() != mount) {
                warnedMount = new WeakReference<>(mount);
                LOG.warn(
                        "RepositoryMount.appliesTo failed; handing out the session without the mount"
                                + " (further failures are logged at DEBUG)",
                        e);
            } else {
                LOG.debug("RepositoryMount.appliesTo failed; handing out the session without the mount", e);
            }
            return false;
        }
    }

    /** Logs out {@code session}, which is not handed out because of {@code failure}. */
    static void logout(Session session, Throwable failure) {
        try {
            session.logout();
        } catch (RuntimeException e) {
            failure.addSuppressed(e);
        }
    }

    Session impersonate(Credentials credentials, Session jcr, Session mount) throws RepositoryException {
        return jcr instanceof JackrabbitSession
                ? new ProxyJackrabbitSession(
                        this,
                        (JackrabbitSession) jcr.impersonate(credentials),
                        mount.impersonate(credentials),
                        this.mountPoints)
                : new ProxySession<>(
                        this, jcr.impersonate(credentials), mount.impersonate(credentials), this.mountPoints);
    }
}
