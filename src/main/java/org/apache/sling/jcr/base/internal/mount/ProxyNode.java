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
import javax.jcr.Binary;
import javax.jcr.InvalidItemStateException;
import javax.jcr.InvalidLifecycleTransitionException;
import javax.jcr.Item;
import javax.jcr.ItemExistsException;
import javax.jcr.ItemNotFoundException;
import javax.jcr.MergeException;
import javax.jcr.NoSuchWorkspaceException;
import javax.jcr.Node;
import javax.jcr.NodeIterator;
import javax.jcr.PathNotFoundException;
import javax.jcr.Property;
import javax.jcr.PropertyIterator;
import javax.jcr.RepositoryException;
import javax.jcr.UnsupportedRepositoryOperationException;
import javax.jcr.Value;
import javax.jcr.ValueFormatException;
import javax.jcr.lock.Lock;
import javax.jcr.lock.LockException;
import javax.jcr.nodetype.ConstraintViolationException;
import javax.jcr.nodetype.NoSuchNodeTypeException;
import javax.jcr.nodetype.NodeDefinition;
import javax.jcr.nodetype.NodeType;
import javax.jcr.version.ActivityViolationException;
import javax.jcr.version.Version;
import javax.jcr.version.VersionException;
import javax.jcr.version.VersionHistory;

import java.io.InputStream;
import java.math.BigDecimal;
import java.util.Calendar;

import org.apache.jackrabbit.api.JackrabbitNode;
import org.apache.jackrabbit.oak.commons.PathUtils;

public class ProxyNode extends ProxyItem<Node> implements Node, JackrabbitNode {
    public ProxyNode(ProxySession mountSession, Node node) {
        super(mountSession, node);
    }

    @Override
    public Node addNode(String relPath)
            throws ItemExistsException, PathNotFoundException, VersionException, ConstraintViolationException,
                    LockException, RepositoryException {
        return mountSession.addNode(getPath(), concat(getPath(), relPath), relPath);
    }

    @Override
    public Node addNode(String relPath, String primaryNodeTypeName)
            throws ItemExistsException, PathNotFoundException, NoSuchNodeTypeException, LockException, VersionException,
                    ConstraintViolationException, RepositoryException {
        return mountSession.addNode(getPath(), concat(getPath(), relPath), relPath, primaryNodeTypeName);
    }

    @Override
    public void orderBefore(String srcChildRelPath, String destChildRelPath)
            throws UnsupportedRepositoryOperationException, VersionException, ConstraintViolationException,
                    ItemNotFoundException, LockException, RepositoryException {
        this.delegate.orderBefore(srcChildRelPath, destChildRelPath);
    }

    @Override
    public Property setProperty(String name, Value value)
            throws ValueFormatException, VersionException, LockException, ConstraintViolationException,
                    RepositoryException {
        return this.mountSession.wrap(this.delegate.setProperty(name, value));
    }

    @Override
    public Property setProperty(String name, Value value, int type)
            throws ValueFormatException, VersionException, LockException, ConstraintViolationException,
                    RepositoryException {
        return this.mountSession.wrap(this.delegate.setProperty(name, value, type));
    }

    @Override
    public Property setProperty(String name, Value[] values)
            throws ValueFormatException, VersionException, LockException, ConstraintViolationException,
                    RepositoryException {
        return this.mountSession.wrap(this.delegate.setProperty(name, values));
    }

    @Override
    public Property setProperty(String name, Value[] values, int type)
            throws ValueFormatException, VersionException, LockException, ConstraintViolationException,
                    RepositoryException {
        return this.mountSession.wrap(this.delegate.setProperty(name, values, type));
    }

    @Override
    public Property setProperty(String name, String[] values)
            throws ValueFormatException, VersionException, LockException, ConstraintViolationException,
                    RepositoryException {
        return this.mountSession.wrap(this.delegate.setProperty(name, values));
    }

    @Override
    public Property setProperty(String name, String[] values, int type)
            throws ValueFormatException, VersionException, LockException, ConstraintViolationException,
                    RepositoryException {
        return this.mountSession.wrap(this.delegate.setProperty(name, values, type));
    }

    @Override
    public Property setProperty(String name, String value)
            throws ValueFormatException, VersionException, LockException, ConstraintViolationException,
                    RepositoryException {
        return this.mountSession.wrap(this.delegate.setProperty(name, value));
    }

    @Override
    public Property setProperty(String name, String value, int type)
            throws ValueFormatException, VersionException, LockException, ConstraintViolationException,
                    RepositoryException {
        return this.mountSession.wrap(this.delegate.setProperty(name, value, type));
    }

    @Override
    public Property setProperty(String name, InputStream value)
            throws ValueFormatException, VersionException, LockException, ConstraintViolationException,
                    RepositoryException {
        return this.mountSession.wrap(this.delegate.setProperty(name, value));
    }

    @Override
    public Property setProperty(String name, Binary value)
            throws ValueFormatException, VersionException, LockException, ConstraintViolationException,
                    RepositoryException {
        return this.mountSession.wrap(this.delegate.setProperty(name, value));
    }

    @Override
    public Property setProperty(String name, boolean value)
            throws ValueFormatException, VersionException, LockException, ConstraintViolationException,
                    RepositoryException {
        return this.mountSession.wrap(this.delegate.setProperty(name, value));
    }

    @Override
    public Property setProperty(String name, double value)
            throws ValueFormatException, VersionException, LockException, ConstraintViolationException,
                    RepositoryException {
        return this.mountSession.wrap(this.delegate.setProperty(name, value));
    }

    @Override
    public Property setProperty(String name, BigDecimal value)
            throws ValueFormatException, VersionException, LockException, ConstraintViolationException,
                    RepositoryException {
        return this.mountSession.wrap(this.delegate.setProperty(name, value));
    }

    @Override
    public Property setProperty(String name, long value)
            throws ValueFormatException, VersionException, LockException, ConstraintViolationException,
                    RepositoryException {
        return this.mountSession.wrap(this.delegate.setProperty(name, value));
    }

    @Override
    public Property setProperty(String name, Calendar value)
            throws ValueFormatException, VersionException, LockException, ConstraintViolationException,
                    RepositoryException {
        return this.mountSession.wrap(this.delegate.setProperty(name, value));
    }

    @Override
    public Property setProperty(String name, Node value)
            throws ValueFormatException, VersionException, LockException, ConstraintViolationException,
                    RepositoryException {
        return this.mountSession.wrap(this.delegate.setProperty(name, value));
    }

    @Override
    public Node getNode(String relPath) throws PathNotFoundException, RepositoryException {
        return this.mountSession.getNode(concat(getPath(), relPath));
    }

    @Override
    public NodeIterator getNodes() throws RepositoryException {
        return this.mountSession.getNodes(getPath(), this.delegate.getNodes());
    }

    @Override
    public NodeIterator getNodes(String namePattern) throws RepositoryException {
        return this.mountSession.getNodes(getPath(), this.delegate.getNodes(namePattern));
    }

    @Override
    public NodeIterator getNodes(String[] nameGlobs) throws RepositoryException {
        return this.mountSession.getNodes(getPath(), this.delegate.getNodes(nameGlobs));
    }

    @Override
    public Property getProperty(String relPath) throws PathNotFoundException, RepositoryException {
        // like getNode and hasProperty: the path may lead into or out of a mount point
        return this.mountSession.getProperty(concat(getPath(), relPath));
    }

    @Override
    public PropertyIterator getProperties() throws RepositoryException {
        return this.mountSession.wrap(this.delegate.getProperties());
    }

    @Override
    public PropertyIterator getProperties(String namePattern) throws RepositoryException {
        return this.mountSession.wrap(this.delegate.getProperties(namePattern));
    }

    @Override
    public PropertyIterator getProperties(String[] nameGlobs) throws RepositoryException {
        return this.mountSession.wrap(this.delegate.getProperties(nameGlobs));
    }

    @Override
    public Item getPrimaryItem() throws ItemNotFoundException, RepositoryException {
        return this.mountSession.wrap(this.delegate.getPrimaryItem());
    }

    @Override
    public String getUUID() throws UnsupportedRepositoryOperationException, RepositoryException {
        return this.delegate.getUUID();
    }

    @Override
    public String getIdentifier() throws RepositoryException {
        return this.delegate.getIdentifier();
    }

    @Override
    public int getIndex() throws RepositoryException {
        return this.delegate.getIndex();
    }

    @Override
    public PropertyIterator getReferences() throws RepositoryException {
        return this.mountSession.wrap(this.delegate.getReferences());
    }

    @Override
    public PropertyIterator getReferences(String name) throws RepositoryException {
        return this.mountSession.wrap(this.delegate.getReferences(name));
    }

    @Override
    public PropertyIterator getWeakReferences() throws RepositoryException {
        return this.mountSession.wrap(this.delegate.getWeakReferences());
    }

    @Override
    public PropertyIterator getWeakReferences(String name) throws RepositoryException {
        return this.mountSession.wrap(this.delegate.getWeakReferences(name));
    }

    @Override
    public boolean hasNode(String relPath) throws RepositoryException {
        return this.mountSession.nodeExists(concat(getPath(), relPath));
    }

    @Override
    public boolean hasProperty(String relPath) throws RepositoryException {
        return this.mountSession.propertyExists(concat(getPath(), relPath));
    }

    @Override
    public boolean hasNodes() throws RepositoryException {
        return this.mountSession.hasNodes(this.delegate);
    }

    @Override
    public boolean hasProperties() throws RepositoryException {
        return this.delegate.hasProperties();
    }

    @Override
    public NodeType getPrimaryNodeType() throws RepositoryException {
        return this.delegate.getPrimaryNodeType();
    }

    @Override
    public NodeType[] getMixinNodeTypes() throws RepositoryException {
        return this.delegate.getMixinNodeTypes();
    }

    @Override
    public boolean isNodeType(String nodeTypeName) throws RepositoryException {
        return this.delegate.isNodeType(nodeTypeName);
    }

    @Override
    public void setPrimaryType(String nodeTypeName)
            throws NoSuchNodeTypeException, VersionException, ConstraintViolationException, LockException,
                    RepositoryException {
        this.delegate.setPrimaryType(nodeTypeName);
    }

    @Override
    public void addMixin(String mixinName)
            throws NoSuchNodeTypeException, VersionException, ConstraintViolationException, LockException,
                    RepositoryException {
        this.delegate.addMixin(mixinName);
    }

    @Override
    public void removeMixin(String mixinName)
            throws NoSuchNodeTypeException, VersionException, ConstraintViolationException, LockException,
                    RepositoryException {
        this.delegate.removeMixin(mixinName);
    }

    @Override
    public boolean canAddMixin(String mixinName) throws NoSuchNodeTypeException, RepositoryException {
        return this.delegate.canAddMixin(mixinName);
    }

    @Override
    public NodeDefinition getDefinition() throws RepositoryException {
        return this.delegate.getDefinition();
    }

    @Override
    public Version checkin()
            throws VersionException, UnsupportedRepositoryOperationException, InvalidItemStateException, LockException,
                    RepositoryException {
        return this.delegate.checkin();
    }

    @Override
    public void checkout()
            throws UnsupportedRepositoryOperationException, LockException, ActivityViolationException,
                    RepositoryException {
        this.delegate.checkout();
    }

    @Override
    public void doneMerge(Version version)
            throws VersionException, InvalidItemStateException, UnsupportedRepositoryOperationException,
                    RepositoryException {
        this.delegate.doneMerge(version);
    }

    @Override
    public void cancelMerge(Version version)
            throws VersionException, InvalidItemStateException, UnsupportedRepositoryOperationException,
                    RepositoryException {
        this.delegate.cancelMerge(version);
    }

    @Override
    public void update(String srcWorkspace)
            throws NoSuchWorkspaceException, AccessDeniedException, LockException, InvalidItemStateException,
                    RepositoryException {
        this.delegate.update(srcWorkspace);
    }

    @Override
    public NodeIterator merge(String srcWorkspace, boolean bestEffort)
            throws NoSuchWorkspaceException, AccessDeniedException, MergeException, LockException,
                    InvalidItemStateException, RepositoryException {
        return this.mountSession.wrap(this.delegate.merge(srcWorkspace, bestEffort));
    }

    @Override
    public String getCorrespondingNodePath(String workspaceName)
            throws ItemNotFoundException, NoSuchWorkspaceException, AccessDeniedException, RepositoryException {
        return this.delegate.getCorrespondingNodePath(workspaceName);
    }

    @Override
    public NodeIterator getSharedSet() throws RepositoryException {
        return this.mountSession.wrap(this.delegate.getSharedSet());
    }

    @Override
    public void removeSharedSet()
            throws VersionException, LockException, ConstraintViolationException, RepositoryException {
        this.delegate.removeSharedSet();
    }

    @Override
    public void removeShare()
            throws VersionException, LockException, ConstraintViolationException, RepositoryException {
        this.delegate.removeShare();
    }

    @Override
    public boolean isCheckedOut() throws RepositoryException {
        return this.delegate.isCheckedOut();
    }

    @Override
    public void restore(String versionName, boolean removeExisting)
            throws VersionException, ItemExistsException, UnsupportedRepositoryOperationException, LockException,
                    InvalidItemStateException, RepositoryException {
        this.delegate.restore(versionName, removeExisting);
    }

    @Override
    public void restore(Version version, boolean removeExisting)
            throws VersionException, ItemExistsException, InvalidItemStateException,
                    UnsupportedRepositoryOperationException, LockException, RepositoryException {
        this.delegate.restore(version, removeExisting);
    }

    @Override
    public void restore(Version version, String relPath, boolean removeExisting)
            throws PathNotFoundException, ItemExistsException, VersionException, ConstraintViolationException,
                    UnsupportedRepositoryOperationException, LockException, InvalidItemStateException,
                    RepositoryException {
        this.delegate.restore(version, relPath, removeExisting);
    }

    @Override
    public void restoreByLabel(String versionLabel, boolean removeExisting)
            throws VersionException, ItemExistsException, UnsupportedRepositoryOperationException, LockException,
                    InvalidItemStateException, RepositoryException {
        this.delegate.restoreByLabel(versionLabel, removeExisting);
    }

    @Override
    public VersionHistory getVersionHistory() throws UnsupportedRepositoryOperationException, RepositoryException {
        return this.delegate.getVersionHistory();
    }

    @Override
    public Version getBaseVersion() throws UnsupportedRepositoryOperationException, RepositoryException {
        return this.delegate.getBaseVersion();
    }

    @Override
    public Lock lock(boolean isDeep, boolean isSessionScoped)
            throws UnsupportedRepositoryOperationException, LockException, AccessDeniedException,
                    InvalidItemStateException, RepositoryException {
        return this.mountSession.wrap(this.delegate.lock(isDeep, isSessionScoped));
    }

    @Override
    public Lock getLock()
            throws UnsupportedRepositoryOperationException, LockException, AccessDeniedException, RepositoryException {
        return this.mountSession.wrap(this.delegate.getLock());
    }

    @Override
    public void unlock()
            throws UnsupportedRepositoryOperationException, LockException, AccessDeniedException,
                    InvalidItemStateException, RepositoryException {
        this.delegate.unlock();
    }

    @Override
    public boolean holdsLock() throws RepositoryException {
        return this.delegate.holdsLock();
    }

    @Override
    public boolean isLocked() throws RepositoryException {
        return this.delegate.isLocked();
    }

    @Override
    public void followLifecycleTransition(String transition)
            throws UnsupportedRepositoryOperationException, InvalidLifecycleTransitionException, RepositoryException {
        this.delegate.followLifecycleTransition(transition);
    }

    @Override
    public String[] getAllowedLifecycleTransistions()
            throws UnsupportedRepositoryOperationException, RepositoryException {
        return this.delegate.getAllowedLifecycleTransistions();
    }

    // --- org.apache.jackrabbit.api.JackrabbitNode ---------------------------------------------------------
    // Callers commonly cast nodes of a Jackrabbit/Oak repository to JackrabbitNode, so a proxy that implemented
    // only javax.jcr.Node would fail with a ClassCastException on those paths whenever a mount is active.
    // getNodeOrNull, getPropertyOrNull and getParentOrNull keep their defaults, which resolve through this proxy;
    // getEstimatedDescendantNodeCount (below) reaches the wrapped node, where the default would return -1.
    // rename() and setMixins() are write operations delegated to the wrapped node when it is itself a JackrabbitNode.

    /**
     * The wrapped node's estimate, or {@code -1} (unknown) when it is not a {@code JackrabbitNode}. The estimate
     * is the one of the side that serves this node: for a repository node above a mount point it does not cover
     * the mount.
     */
    @Override
    public long getEstimatedDescendantNodeCount() throws RepositoryException {
        return this.delegate instanceof JackrabbitNode
                ? ((JackrabbitNode) this.delegate).getEstimatedDescendantNodeCount()
                : -1;
    }

    @Override
    public void rename(String newName) throws RepositoryException {
        // like ProxySession.move: a node cannot be moved across a mount boundary
        String path = getPath();
        String newPath = PathUtils.concat(PathUtils.getParentPath(path), newName);
        if (this.mountSession.isMount(path) != this.mountSession.isMount(newPath)) {
            throw new IllegalStateException("Rename between jcr and mount not supported");
        }
        if (this.delegate instanceof JackrabbitNode) {
            ((JackrabbitNode) this.delegate).rename(newName);
        } else {
            throw new UnsupportedRepositoryOperationException(
                    "rename is not supported on a non-Jackrabbit mounted node");
        }
    }

    @Override
    public void setMixins(String[] mixinNames)
            throws NoSuchNodeTypeException, VersionException, ConstraintViolationException, LockException,
                    RepositoryException {
        if (this.delegate instanceof JackrabbitNode) {
            ((JackrabbitNode) this.delegate).setMixins(mixinNames);
        } else {
            throw new UnsupportedRepositoryOperationException(
                    "setMixins is not supported on a non-Jackrabbit mounted node");
        }
    }
}
