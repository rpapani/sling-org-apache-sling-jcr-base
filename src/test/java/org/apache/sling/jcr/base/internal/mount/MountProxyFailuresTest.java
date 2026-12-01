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

import javax.jcr.AccessDeniedException;
import javax.jcr.LoginException;
import javax.jcr.Node;
import javax.jcr.Property;
import javax.jcr.Repository;
import javax.jcr.RepositoryException;
import javax.jcr.Session;
import javax.jcr.Workspace;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

import org.apache.jackrabbit.api.JackrabbitNode;
import org.apache.jackrabbit.api.JackrabbitRepository;
import org.apache.sling.jcr.base.spi.RepositoryMount;
import org.junit.Assert;
import org.junit.Test;
import org.mockito.InOrder;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

/**
 * Failure paths of the mount proxies: targets compiled against an older Jackrabbit API, renames across a mount
 * boundary, and mounts that fail while a session is being combined with them.
 */
public class MountProxyFailuresTest {

    /** Methods of newer Jackrabbit APIs, as the running API declares them. */
    public interface NewerJackrabbitNode extends Node, JackrabbitNode {
        Property getPropertyOrNull(String relPath) throws RepositoryException;

        long getEstimatedDescendantNodeCount() throws RepositoryException;
    }

    @Test
    public void aTargetCompiledAgainstAnOlderApiIsTreatedAsLackingTheMethod() throws RepositoryException {
        MethodHandle getPropertyOrNull =
                JackrabbitMethods.find(NewerJackrabbitNode.class, "getPropertyOrNull", Property.class);
        Assert.assertNotNull(getPropertyOrNull);

        // what the JVM throws when the target's class has no implementation of the interface method
        NewerJackrabbitNode old = mock(NewerJackrabbitNode.class);
        when(old.getPropertyOrNull("p")).thenThrow(new AbstractMethodError("getPropertyOrNull"));
        Assert.assertSame(JackrabbitMethods.UNAVAILABLE, JackrabbitMethods.onNode(getPropertyOrNull, old, "p"));
        Assert.assertSame(JackrabbitMethods.UNAVAILABLE, JackrabbitMethods.onNode(getPropertyOrNull, old, "p"));
        // remembered for the class: the error is provoked once only
        verify(old, times(1)).getPropertyOrNull("p");

        // a target of another class is still called, and its other failures still propagate
        NewerJackrabbitNode current =
                mock(NewerJackrabbitNode.class, withSettings().extraInterfaces(Runnable.class));
        Assert.assertNotSame(old.getClass(), current.getClass());
        Property property = mock(Property.class);
        when(current.getPropertyOrNull("p")).thenReturn(property);
        when(current.getPropertyOrNull("broken")).thenThrow(new RepositoryException("broken"));
        Assert.assertSame(property, JackrabbitMethods.onNode(getPropertyOrNull, current, "p"));
        Assert.assertThrows(
                RepositoryException.class, () -> JackrabbitMethods.onNode(getPropertyOrNull, current, "broken"));
    }

    @Test
    public void aNoArgumentMethodIsForwardedWhereAvailable() throws RepositoryException {
        MethodHandle count =
                JackrabbitMethods.findNoArg(NewerJackrabbitNode.class, "getEstimatedDescendantNodeCount", long.class);
        Assert.assertNotNull(count);
        Assert.assertNull(JackrabbitMethods.findNoArg(JackrabbitNode.class, "noSuchMethod", long.class));

        NewerJackrabbitNode node =
                mock(NewerJackrabbitNode.class, withSettings().extraInterfaces(Cloneable.class));
        when(node.getEstimatedDescendantNodeCount()).thenReturn(42L);
        Assert.assertEquals(42L, JackrabbitMethods.onNode(count, node));
        Assert.assertSame(JackrabbitMethods.UNAVAILABLE, JackrabbitMethods.onNode(null, node));
        Assert.assertSame(JackrabbitMethods.UNAVAILABLE, JackrabbitMethods.onNode(count, new Object()));

        NewerJackrabbitNode old = mock(NewerJackrabbitNode.class, withSettings().extraInterfaces(Comparable.class));
        when(old.getEstimatedDescendantNodeCount()).thenThrow(new AbstractMethodError());
        Assert.assertSame(JackrabbitMethods.UNAVAILABLE, JackrabbitMethods.onNode(count, old));
    }

    @Test
    public void renameDoesNotCrossAMountBoundary() throws RepositoryException {
        ProxySession<Session> session =
                new ProxySession<>(null, mock(Session.class), mock(Session.class), Collections.singleton("/mount"));

        Node repositoryNode = node("/other");
        ProxyNode proxy = new ProxyNode(session, repositoryNode);
        Assert.assertThrows(IllegalStateException.class, () -> proxy.rename("mount"));
        verify((JackrabbitNode) repositoryNode, never()).rename(any());
        proxy.rename("renamed");
        verify((JackrabbitNode) repositoryNode).rename("renamed");

        Node mountPoint = node("/mount");
        Assert.assertThrows(IllegalStateException.class, () -> new ProxyNode(session, mountPoint).rename("other"));
        verify((JackrabbitNode) mountPoint, never()).rename(any());

        Node mountNode = node("/mount/a");
        new ProxyNode(session, mountNode).rename("b");
        verify((JackrabbitNode) mountNode).rename("b");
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

    private static RepositoryMount failingMount() throws RepositoryException {
        RepositoryMount mount = mock(RepositoryMount.class);
        when(mount.appliesTo(any())).thenReturn(true);
        when(mount.login(any(), any(), any())).thenThrow(new LoginException("mount down"));
        return mount;
    }

    /** A node of a Jackrabbit repository at {@code path}. */
    private static Node node(String path) throws RepositoryException {
        Node node = mock(Node.class, withSettings().extraInterfaces(JackrabbitNode.class));
        when(node.getPath()).thenReturn(path);
        return node;
    }

    private static int occurrences(String text, String part) {
        int count = 0;
        for (int i = text.indexOf(part); i >= 0; i = text.indexOf(part, i + part.length())) {
            count++;
        }
        return count;
    }

    @Test
    public void theMountSavesFirstAndCanRefuseASaveBeforeTheMainSessionCommits() throws RepositoryException {
        Session jcr = mock(Session.class);
        Session mount = mock(Session.class);
        ProxySession<Session> session = new ProxySession<>(null, jcr, mount, Collections.singleton("/mount"));

        session.save();
        InOrder order = inOrder(mount, jcr);
        order.verify(mount).save();
        order.verify(jcr).save();

        Session refusing = mock(Session.class);
        doThrow(new AccessDeniedException("refused")).when(refusing).save();
        Session jcr2 = mock(Session.class);
        ProxySession<Session> refused = new ProxySession<>(null, jcr2, refusing, Collections.singleton("/mount"));
        Assert.assertThrows(AccessDeniedException.class, refused::save);
        verify(jcr2, never()).save();
    }
}
