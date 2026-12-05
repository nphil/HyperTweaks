/* SPDX-License-Identifier: AGPL-3.0-or-later */
package android.app;

import android.os.Binder;
import android.os.RemoteException;

/** Compile-only hidden API stub. Runtime uses the framework implementation (a Binder that is told about task changes). */
@SuppressWarnings("unused")
public abstract class TaskStackListener extends Binder {
    public TaskStackListener() { throw new UnsupportedOperationException("stub"); }

    public void onTaskStackChanged() throws RemoteException { }
}
