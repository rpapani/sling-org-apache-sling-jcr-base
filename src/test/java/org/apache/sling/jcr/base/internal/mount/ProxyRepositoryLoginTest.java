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

import javax.jcr.LoginException;
import javax.jcr.Repository;
import javax.jcr.RepositoryException;
import javax.jcr.Session;
import javax.jcr.Workspace;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.apache.jackrabbit.api.JackrabbitRepository;
import org.apache.sling.jcr.base.spi.RepositoryMount;
import org.junit.Assert;
import org.junit.Test;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Combining a session with a mount: a session that cannot be handed out is logged out. */
public class ProxyRepositoryLoginTest {

    @Test
    public void aFailingMountLoginDoesNotLeakTheSession() throws RepositoryException {
        Session jcrSession = mock(Session.class);
        Repository jcr = mock(Repository.class);
        when(jcr.login(null, null)).thenReturn(jcrSession);
        RepositoryMount mount = failingMount();

        ProxyRepository<Repository> repository = new ProxyRepository<>(jcr, mount, Collections.singleton("/mount"));
        Assert.assertThrows(LoginException.class, repository::login);
        verify(jcrSession).logout();
    }

    @Test
    public void aFailingMountLoginDoesNotLeakTheJackrabbitSession() throws RepositoryException {
        Session jcrSession = mock(Session.class);
        JackrabbitRepository jcr = mock(JackrabbitRepository.class);
        when(jcr.login(null, null, null)).thenReturn(jcrSession);
        RepositoryMount mount = failingMount();

        ProxyJackrabbitRepository repository =
                new ProxyJackrabbitRepository(jcr, mount, Collections.singleton("/mount"));
        Assert.assertThrows(LoginException.class, () -> repository.login(null, null, null));
        verify(jcrSession).logout();
    }

    @Test
    public void aFailingMountLoginDoesNotLeakAWrappedSession() throws RepositoryException {
        Session session = mock(Session.class);
        Workspace workspace = mock(Workspace.class);
        when(workspace.getName()).thenReturn("default");
        when(session.getWorkspace()).thenReturn(workspace);
        when(session.getUserID()).thenReturn("service");
        RepositoryMount mount = failingMount();

        ProxyRepository<Repository> repository =
                new ProxyRepository<>(mock(Repository.class), mount, Collections.singleton("/mount"));
        Assert.assertThrows(LoginException.class, () -> repository.wrap(session));
        verify(session).logout();
    }

    @Test
    public void theMountGetsTheParentSessionUnderTheDocumentedKey() throws RepositoryException {
        AtomicReference<Map<String, Object>> received = new AtomicReference<>();
        RepositoryMount mount = mock(RepositoryMount.class);
        when(mount.appliesTo(any())).thenReturn(true);
        when(mount.login(any(), any(), any())).thenAnswer(invocation -> {
            received.set(invocation.getArgument(2));
            return mock(Session.class);
        });

        // JackrabbitRepository.login(Credentials, String, Map)
        Session jcrSession = mock(Session.class);
        JackrabbitRepository jackrabbit = mock(JackrabbitRepository.class);
        when(jackrabbit.login(null, null, null)).thenReturn(jcrSession);
        new ProxyJackrabbitRepository(jackrabbit, mount, Collections.singleton("/mount")).login(null, null, null);
        Assert.assertSame(jcrSession, received.get().get(RepositoryMount.PARENT_SESSION_KEY));

        // Repository.login(Credentials, String)
        Session plainSession = mock(Session.class);
        Repository plain = mock(Repository.class);
        when(plain.login(null, null)).thenReturn(plainSession);
        new ProxyRepository<>(plain, mount, Collections.singleton("/mount")).login();
        Assert.assertSame(plainSession, received.get().get(RepositoryMount.PARENT_SESSION_KEY));
    }

    @Test
    public void aFailingAppliesToDoesNotLeakTheSession() throws RepositoryException {
        Session jcrSession = mock(Session.class);
        Repository jcr = mock(Repository.class);
        when(jcr.login(null, null)).thenReturn(jcrSession);
        RepositoryMount mount = mock(RepositoryMount.class);
        when(mount.appliesTo(jcrSession)).thenThrow(new LinkageError("broken mount"));

        ProxyRepository<Repository> repository = new ProxyRepository<>(jcr, mount, Collections.singleton("/mount"));
        Assert.assertThrows(LinkageError.class, repository::login);
        verify(jcrSession).logout();
    }

    @Test
    public void aRepeatedlyFailingAppliesToLogsOneWarningPerMount() throws RepositoryException {
        RepositoryMount mount = mock(RepositoryMount.class);
        when(mount.appliesTo(any())).thenThrow(new IllegalStateException("broken mount"));
        RepositoryMount other = mock(RepositoryMount.class);
        when(other.appliesTo(any())).thenThrow(new IllegalStateException("other broken mount"));

        PrintStream err = System.err;
        ByteArrayOutputStream captured = new ByteArrayOutputStream();
        System.setErr(new PrintStream(captured, true));
        try {
            // a proxy repository is created for every lookup of the repository
            for (int i = 0; i < 3; i++) {
                Assert.assertFalse(new ProxyRepository<>(mock(Repository.class), mount, Collections.singleton("/m"))
                        .appliesTo(mock(Session.class)));
            }
            Assert.assertFalse(new ProxyRepository<>(mock(Repository.class), other, Collections.singleton("/m"))
                    .appliesTo(mock(Session.class)));
        } finally {
            System.setErr(err);
        }
        String log = new String(captured.toByteArray(), StandardCharsets.UTF_8);
        Assert.assertEquals(log, 2, occurrences(log, "WARN"));
        Assert.assertEquals(log, 1, occurrences(log, "java.lang.IllegalStateException: broken mount"));
        Assert.assertEquals(log, 1, occurrences(log, "java.lang.IllegalStateException: other broken mount"));
    }

    private static int occurrences(String text, String part) {
        int count = 0;
        for (int i = text.indexOf(part); i >= 0; i = text.indexOf(part, i + part.length())) {
            count++;
        }
        return count;
    }

    private static RepositoryMount failingMount() throws RepositoryException {
        RepositoryMount mount = mock(RepositoryMount.class);
        when(mount.appliesTo(any())).thenReturn(true);
        when(mount.login(any(), any(), any())).thenThrow(new LoginException("mount down"));
        return mount;
    }
}
