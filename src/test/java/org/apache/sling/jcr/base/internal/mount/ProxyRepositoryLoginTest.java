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

import java.util.Collections;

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

    private static RepositoryMount failingMount() throws RepositoryException {
        RepositoryMount mount = mock(RepositoryMount.class);
        when(mount.login(any(), any(), any())).thenThrow(new LoginException("mount down"));
        return mount;
    }
}
