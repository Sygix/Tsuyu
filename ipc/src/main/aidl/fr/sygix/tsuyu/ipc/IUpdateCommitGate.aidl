/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ipc;
import fr.sygix.tsuyu.ipc.IUpdateCommit;

interface IUpdateCommitGate {
    boolean commit(IUpdateCommit operation);
    boolean stage(int sessionId);
}
