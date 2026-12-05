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

import javax.jcr.Node;
import javax.jcr.Property;
import javax.jcr.RepositoryException;
import javax.jcr.Session;
import javax.jcr.UnsupportedRepositoryOperationException;

import java.util.Collections;

import org.apache.jackrabbit.api.JackrabbitNode;
import org.apache.jackrabbit.api.JackrabbitSession;
import org.junit.Assert;
import org.junit.Test;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

/**
 * The mount proxies implement the Jackrabbit API: Jackrabbit API calls are forwarded to the side that serves
 * the item.
 */
public class ProxyJackrabbitApiTest {

    @Test
    public void proxiedNodesAreJackrabbitNodes() throws RepositoryException {
        ProxySession<Session> session =
                new ProxySession<>(null, mock(Session.class), mock(Session.class), Collections.singleton("/mount"));
        Assert.assertTrue(session.wrap(node("/a")) instanceof JackrabbitNode);
        Assert.assertTrue(session.wrap(node("/mount/a")) instanceof JackrabbitNode);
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
    public void theEstimateComesFromTheWrappedNode() throws RepositoryException {
        ProxySession<Session> session =
                new ProxySession<>(null, mock(Session.class), mock(Session.class), Collections.singleton("/mount"));
        Node repositoryNode = node("/a");
        when(((JackrabbitNode) repositoryNode).getEstimatedDescendantNodeCount())
                .thenReturn(42L);
        Assert.assertEquals(42L, new ProxyNode(session, repositoryNode).getEstimatedDescendantNodeCount());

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
    public void setMixinsReachesTheWrappedNode() throws RepositoryException {
        ProxySession<Session> session =
                new ProxySession<>(null, mock(Session.class), mock(Session.class), Collections.singleton("/mount"));
        Node repositoryNode = node("/a");
        String[] mixins = {"mix:title"};
        new ProxyNode(session, repositoryNode).setMixins(mixins);
        verify((JackrabbitNode) repositoryNode).setMixins(mixins);

        Node plain = mock(Node.class);
        Assert.assertThrows(
                UnsupportedRepositoryOperationException.class, () -> new ProxyNode(session, plain).setMixins(mixins));
    }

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
    public void nodeOrNullLookupsTakeOneCallOnTheWrappedNode() throws RepositoryException {
        ProxySession<Session> session =
                new ProxySession<>(null, mock(Session.class), mock(Session.class), Collections.singleton("/mount"));
        Node repositoryNode = node("/a");
        JackrabbitNode jackrabbitNode = (JackrabbitNode) repositoryNode;
        Node child = node("/a/b");
        when(jackrabbitNode.getNodeOrNull("b")).thenReturn((JackrabbitNode) child);
        Property property = mock(Property.class);
        when(jackrabbitNode.getPropertyOrNull("b/p")).thenReturn(property);

        ProxyNode proxy = new ProxyNode(session, repositoryNode);
        Assert.assertEquals("/a/b", proxy.getNodeOrNull("b").getPath());
        Assert.assertTrue(proxy.getPropertyOrNull("b/p") instanceof ProxyProperty);
        Assert.assertNull(proxy.getNodeOrNull("missing"));
        // one lookup each: no has-then-get pair
        verify(repositoryNode, never()).hasNode(any());
        verify(repositoryNode, never()).hasProperty(any());
    }

    /** A node of a Jackrabbit repository at {@code path}. */
    static Node node(String path) throws RepositoryException {
        Node node = mock(Node.class, withSettings().extraInterfaces(JackrabbitNode.class));
        when(node.getPath()).thenReturn(path);
        return node;
    }
}
