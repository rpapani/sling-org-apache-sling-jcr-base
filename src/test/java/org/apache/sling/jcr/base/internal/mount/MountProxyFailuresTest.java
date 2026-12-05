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
import javax.jcr.UnsupportedRepositoryOperationException;
import javax.jcr.Workspace;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;

import org.apache.jackrabbit.api.JackrabbitNode;
import org.apache.jackrabbit.api.JackrabbitRepository;
import org.apache.jackrabbit.api.JackrabbitSession;
import org.apache.sling.jcr.base.spi.RepositoryMount;
import org.junit.Assert;
import org.junit.Test;
import org.mockito.InOrder;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

/**
 * Edge paths of the mount proxies: Jackrabbit API calls forwarded to the serving side, renames across a mount
 * boundary, and mounts that fail while a session is being combined with them.
 */
public class MountProxyFailuresTest {

    @Test
    public void sessionOrNullLookupsTakeOneCallOnTheServingSession() throws RepositoryException {
        JackrabbitSession jcr = mock(JackrabbitSession.class);
        JackrabbitSession mount = mock(JackrabbitSession.class);
        ProxyJackrabbitSession session = new ProxyJackrabbitSession(null, jcr, mount, Collections.singleton("/mount"));

        Node repositoryNode = node("/a");
        when(jcr.getNodeOrNull("/a")).thenReturn(repositoryNode);
        Node found = session.getNodeOrNull("/a");
        Assert.assertTrue(found instanceof ProxyNode);
        Assert.assertEquals("/a", found.getPath());
        Assert.assertNull(session.getNodeOrNull("/mount/missing"));
        verify(jcr).getNodeOrNull("/a");
        verify(mount).getNodeOrNull("/mount/missing");

        Property property = mock(Property.class);
        when(mount.getPropertyOrNull("/mount/p")).thenReturn(property);
        Assert.assertTrue(session.getPropertyOrNull("/mount/p") instanceof ProxyProperty);
        Assert.assertNull(session.getItemOrNull("/b"));
        verify(jcr).getItemOrNull("/b");

        // one lookup each: no exists-then-get pair
        verify(jcr, never()).nodeExists(any());
        verify(jcr, never()).itemExists(any());
        verify(mount, never()).propertyExists(any());
    }

    @Test
    public void aMountWithoutTheJackrabbitApiFallsBackToExistsThenGet() throws RepositoryException {
        JackrabbitSession jcr = mock(JackrabbitSession.class);
        Session mount = mock(Session.class);
        ProxyJackrabbitSession session = new ProxyJackrabbitSession(null, jcr, mount, Collections.singleton("/mount"));
        when(mount.nodeExists("/mount/a")).thenReturn(true);
        Node mountNode = node("/mount/a");
        when(mount.getNode("/mount/a")).thenReturn(mountNode);

        Assert.assertEquals("/mount/a", session.getNodeOrNull("/mount/a").getPath());
        Assert.assertNull(session.getNodeOrNull("/mount/b"));
    }

    @Test
    public void expandedNamesComeFromTheServingSessionForTheUnwrappedItem() throws RepositoryException {
        JackrabbitSession jcr = mock(JackrabbitSession.class);
        JackrabbitSession mount = mock(JackrabbitSession.class);
        ProxyJackrabbitSession session = new ProxyJackrabbitSession(null, jcr, mount, Collections.singleton("/mount"));

        Node repositoryNode = node("/a");
        when(repositoryNode.getSession()).thenReturn(jcr);
        when(jcr.getExpandedPath(repositoryNode)).thenReturn("/{}a");
        when(jcr.getExpandedName(repositoryNode)).thenReturn("{}a");
        Node mountNode = node("/mount/b");
        when(mountNode.getSession()).thenReturn(mount);
        when(mount.getExpandedPath(mountNode)).thenReturn("/{}mount/{}b");

        // Oak accepts only its own items, so the proxy must hand over the wrapped one
        Assert.assertEquals("/{}a", session.getExpandedPath(new ProxyNode(session, repositoryNode)));
        Assert.assertEquals("{}a", session.getExpandedName(new ProxyNode(session, repositoryNode)));
        Assert.assertEquals("/{}mount/{}b", session.getExpandedPath(new ProxyNode(session, mountNode)));
        verify(mount, never()).getExpandedPath(repositoryNode);
        verify(jcr, never()).getExpandedPath(mountNode);
    }

    @Test
    public void expandedNamesOfAMountWithoutTheJackrabbitApiAreUnsupported() throws RepositoryException {
        Session mount = mock(Session.class);
        ProxyJackrabbitSession session =
                new ProxyJackrabbitSession(null, mock(JackrabbitSession.class), mount, Collections.singleton("/mount"));
        Node mountNode = node("/mount/b");
        when(mountNode.getSession()).thenReturn(mount);
        Assert.assertThrows(
                UnsupportedRepositoryOperationException.class,
                () -> session.getExpandedPath(new ProxyNode(session, mountNode)));
    }

    @Test
    public void nodeOrNullLookupsAndTheEstimateReachTheWrappedNode() throws RepositoryException {
        ProxySession<Session> session =
                new ProxySession<>(null, mock(Session.class), mock(Session.class), Collections.singleton("/mount"));
        Node repositoryNode = node("/a");
        JackrabbitNode jackrabbitNode = (JackrabbitNode) repositoryNode;
        Node child = node("/a/b");
        when(jackrabbitNode.getNodeOrNull("b")).thenReturn((JackrabbitNode) child);
        Property property = mock(Property.class);
        when(jackrabbitNode.getPropertyOrNull("b/p")).thenReturn(property);
        when(jackrabbitNode.getEstimatedDescendantNodeCount()).thenReturn(42L);

        ProxyNode proxy = new ProxyNode(session, repositoryNode);
        Assert.assertEquals("/a/b", proxy.getNodeOrNull("b").getPath());
        Assert.assertTrue(proxy.getPropertyOrNull("b/p") instanceof ProxyProperty);
        Assert.assertNull(proxy.getNodeOrNull("missing"));
        Assert.assertEquals(42L, proxy.getEstimatedDescendantNodeCount());
        // one lookup each: no has-then-get pair
        verify(repositoryNode, never()).hasNode(any());
        verify(repositoryNode, never()).hasProperty(any());

        Node plain = mock(Node.class);
        when(plain.getPath()).thenReturn("/plain");
        Assert.assertEquals(-1, new ProxyNode(session, plain).getEstimatedDescendantNodeCount());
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
