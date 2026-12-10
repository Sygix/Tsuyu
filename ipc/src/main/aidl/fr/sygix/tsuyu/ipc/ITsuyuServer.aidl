/*
 * Copyright (C) 2026 Sygix
 * SPDX-License-Identifier: AGPL-3.0-or-later
 */

package fr.sygix.tsuyu.ipc;
import android.content.IntentSender;
import fr.sygix.tsuyu.ipc.IUpdateCommitGate;

import fr.sygix.tsuyu.ipc.ITsuyuDiagnosticsObserver;
import fr.sygix.tsuyu.ipc.ITsuyuDiagnosticsSnapshot;

interface ITsuyuServer {
    int getUid();
    boolean isReady();
    void exit();
    IBinder getClientService();
    Bundle getRequest(String token);
    void confirm(String token, boolean allowed);
    Bundle getAccess();
    void revoke(int uid);
    Bundle getPersistence();
    Bundle preparePersistence();
    Bundle disableKeyExpiry();
    boolean resetRefusal(int uid);
    boolean isIdle();
    Bundle installUpdate(in ParcelFileDescriptor apk, long size, String sha256);
    Bundle installVerifiedUpdate(in ParcelFileDescriptor apk, long size, String sha256, in IntentSender status, IUpdateCommitGate gate);
    boolean reconcileUpdateSession(int sessionId);
    const int UPDATE_COMMIT_UNVERIFIED = 0;
    const int UPDATE_COMMIT_REVOKED = 1;
    const int UPDATE_COMMIT_SETTLED = 2;
    int settleUpdateCommit(int sessionId);
    int chooseAccess(String token, int choice);
    boolean applyAccessAction(int uid, String token, boolean reset);
    ITsuyuDiagnosticsSnapshot getClientDiagnostics();
    void watchClientDiagnostics(ITsuyuDiagnosticsObserver observer, boolean watch);
    Bundle getAccessForDiagnosticsRecovery();
}
