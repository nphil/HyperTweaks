/* SPDX-License-Identifier: AGPL-3.0-or-later */
package android.window;

import android.os.Binder;
import android.os.IBinder;
import android.os.IInterface;
import android.view.SurfaceControl;

/** Compile-only hidden API stub. Runtime uses the framework implementation. */
@SuppressWarnings("unused")
public interface IRemoteTransition extends IInterface {
    void startAnimation(IBinder token, TransitionInfo info, SurfaceControl.Transaction t,
                        IRemoteTransitionFinishedCallback finishCallback);

    void mergeAnimation(IBinder token, TransitionInfo info, SurfaceControl.Transaction t, IBinder mergeTarget,
                        IRemoteTransitionFinishedCallback finishCallback);

    void takeOverAnimation(IBinder token, TransitionInfo info, SurfaceControl.Transaction t,
                           IRemoteTransitionFinishedCallback finishCallback, WindowAnimationState[] states);

    void onTransitionConsumed(IBinder token, boolean aborted);

    abstract class Stub extends Binder implements IRemoteTransition {
        public Stub() { throw new UnsupportedOperationException("stub"); }

        @Override
        public IBinder asBinder() { throw new UnsupportedOperationException("stub"); }
    }
}
