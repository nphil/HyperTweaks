/* SPDX-License-Identifier: AGPL-3.0-or-later */
package android.window;

import android.os.IInterface;
import android.view.SurfaceControl;

/** Compile-only hidden API stub. Runtime uses the framework implementation. */
public interface IRemoteTransitionFinishedCallback extends IInterface {
    void onTransitionFinished(WindowContainerTransaction wct, SurfaceControl.Transaction sct);
}
