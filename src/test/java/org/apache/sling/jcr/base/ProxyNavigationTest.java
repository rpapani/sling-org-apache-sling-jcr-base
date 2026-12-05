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
package org.apache.sling.jcr.base;

import javax.jcr.Item;
import javax.jcr.ItemNotFoundException;
import javax.jcr.Node;
import javax.jcr.Repository;
import javax.jcr.RepositoryException;
import javax.jcr.Session;
import javax.jcr.nodetype.NodeType;

import java.util.Dictionary;
import java.util.Properties;

import org.apache.jackrabbit.api.JackrabbitNode;
import org.apache.sling.jcr.base.internal.mount.ProxyNode;
import org.apache.sling.jcr.base.internal.mount.ProxySession;
import org.apache.sling.jcr.base.spi.RepositoryMount;
import org.apache.sling.testing.mock.jcr.MockJcr;
import org.apache.sling.testing.mock.sling.ResourceResolverType;
import org.apache.sling.testing.mock.sling.junit.SlingContext;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;

/** Navigation through the proxies of a session combined with a mount at {@code /mount}. */
public class ProxyNavigationTest {
    @Rule
    public final SlingContext context = new SlingContext(ResourceResolverType.JCR_MOCK);

    private Repository rootRepository;
    private Repository mountRepository;
    private MockSlingRepositoryManager manager;

    @Before
    public void setup() throws RepositoryException {
        rootRepository = MockJcr.newRepository();
        mountRepository = MockJcr.newRepository();
        manager = new MockSlingRepositoryManager(rootRepository);

        Session root = rootRepository.login();
        Node r = root.getRootNode().addNode("root", NodeType.NT_UNSTRUCTURED);
        r.addNode("a", NodeType.NT_UNSTRUCTURED)
                .addNode("b", NodeType.NT_UNSTRUCTURED)
                .setProperty("p", "root-b");
        root.logout();

        Session mount = mountRepository.login();
        Node m = mount.getRootNode().addNode("mount", NodeType.NT_UNSTRUCTURED);
        m.addNode("a", NodeType.NT_UNSTRUCTURED)
                .addNode("b", NodeType.NT_UNSTRUCTURED)
                .setProperty("p", "mount-b");
        mount.logout();
    }

    private Session loginWithMount() throws RepositoryException {
        Assert.assertTrue(manager.start(context.bundleContext(), "ws", false));
        Properties props = new Properties();
        props.put(RepositoryMount.MOUNT_POINTS_KEY, "/mount");
        context.bundleContext().registerService(RepositoryMount.class.getName(), mountRepository, (Dictionary) props);
        Session session = context.getService(Repository.class).login();
        Assert.assertTrue(session instanceof ProxySession);
        return session;
    }

    @Test
    public void relativeNavigationMatchesAbsoluteLookups() throws RepositoryException {
        Session session = loginWithMount();

        for (String top : new String[] {"/root", "/mount"}) {
            Node start = session.getNode(top);
            Node b = start.getNode("a").getNode("b");
            Assert.assertEquals(top + "/a/b", b.getPath());
            Assert.assertEquals(
                    session.getProperty(top + "/a/b/p").getString(),
                    b.getProperty("p").getString());
            Assert.assertTrue(start.hasNode("a/b"));
            Assert.assertTrue(start.hasProperty("a/b/p"));
            Assert.assertFalse(start.hasNode("a/missing"));
            Assert.assertEquals(top + "/a/b", start.getNode("a/b").getPath());
            Assert.assertEquals(top + "/a", b.getParent().getPath());
            Assert.assertEquals(top, b.getParent().getParent().getPath());
            boolean repositorySide = top.equals("/root");
            Assert.assertEquals(repositorySide, servedByRepository(session, b));
            Assert.assertEquals(repositorySide, servedByRepository(session, b.getParent()));
            Assert.assertEquals(
                    repositorySide, servedByRepository(session, b.getParent().getParent()));
            ProxyNode proxy = (ProxyNode) start;
            Assert.assertEquals(top + "/a/b", ((Node) proxy.getNodeOrNull("a/b")).getPath());
            Assert.assertNull(proxy.getNodeOrNull("a/missing"));
            Assert.assertEquals(
                    session.getProperty(top + "/a/b/p").getString(),
                    proxy.getPropertyOrNull("a/b/p").getString());
            Assert.assertNull(proxy.getPropertyOrNull("a/b/missing"));
            // paths that are not plain descendant paths go through the session
            Assert.assertEquals(top, b.getNode("../..").getPath());
            Assert.assertTrue(b.hasNode(".."));
        }

        // crossing into the mount from the repository side still lands in the mount
        Node rootNode = session.getRootNode();
        Assert.assertEquals(
                "mount-b", rootNode.getNode("mount/a/b").getProperty("p").getString());
        Assert.assertFalse(servedByRepository(session, rootNode.getNode("mount/a/b")));
        Assert.assertFalse(rootNode.hasNode("mount/a/b/c"));
        Assert.assertEquals(
                "mount-b",
                ((ProxyNode) rootNode).getPropertyOrNull("mount/a/b/p").getString());
        Assert.assertNull(((ProxyNode) rootNode).getPropertyOrNull("mount/a/b/missing"));
        // and leaving the mount upwards lands back in the repository
        Node mountParent = session.getNode("/mount").getParent();
        Assert.assertEquals("/", mountParent.getPath());
        Assert.assertTrue(servedByRepository(session, mountParent));
        Assert.assertTrue(mountParent.hasNode("root"));
        session.logout();
    }

    @Test
    public void aRelativePropertyPathIntoAMountIsReadFromTheMount() throws RepositoryException {
        Session session = loginWithMount();
        Node rootNode = session.getRootNode();
        // like hasProperty, getProperty resolves a path that crosses into the mount in the mount
        Assert.assertTrue(rootNode.hasProperty("mount/a/b/p"));
        Assert.assertEquals("mount-b", rootNode.getProperty("mount/a/b/p").getString());
        Assert.assertEquals(
                "mount-b", session.getNode("/mount").getProperty("a/b/p").getString());
        Assert.assertEquals("root-b", rootNode.getProperty("root/a/b/p").getString());
        session.logout();
    }

    @Test
    public void theRootHasNoParent() throws RepositoryException {
        Session session = loginWithMount();
        Node rootNode = session.getRootNode();
        try {
            rootNode.getParent();
            Assert.fail("the root must not have a parent");
        } catch (ItemNotFoundException expected) {
            // JCR contract; JackrabbitNode.getParentOrNull relies on it to return null
        }
        Assert.assertNull(((JackrabbitNode) rootNode).getParentOrNull());
        // walking up ends at the root
        Node node = session.getNode("/mount/a/b");
        int steps = 0;
        while (!"/".equals(node.getPath())) {
            node = node.getParent();
            Assert.assertTrue("walked past the root", ++steps <= 3);
        }
        Assert.assertEquals(3, steps);
        session.logout();
    }

    /** Whether {@code item}, read through the proxy {@code session}, was served by the repository (not the mount). */
    private static boolean servedByRepository(Session session, Item item) throws RepositoryException {
        ProxySession<?> proxy = (ProxySession<?>) session;
        return proxy.unwrap(item).getSession() == proxy.jcr;
    }
}
