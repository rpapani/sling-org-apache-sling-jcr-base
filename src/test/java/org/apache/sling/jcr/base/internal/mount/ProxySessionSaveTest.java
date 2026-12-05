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
import javax.jcr.RepositoryException;
import javax.jcr.Session;

import java.util.Collections;

import org.junit.Assert;
import org.junit.Test;
import org.mockito.InOrder;

import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

public class ProxySessionSaveTest {

    @Test
    public void theMountSavesFirstAndCanRefuseASaveBeforeTheRepositoryCommits() throws RepositoryException {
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
