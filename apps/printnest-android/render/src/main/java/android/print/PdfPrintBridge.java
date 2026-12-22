package android.print;

import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.ParcelFileDescriptor;

/**
 * Runs a PrintDocumentAdapter without the system print dialog and writes its PDF to a file.
 * The two callback classes can only be created from inside this package. If a phone refuses that,
 * the caller falls back to drawing the page itself.
 */
public final class PdfPrintBridge {
    private PdfPrintBridge() {}

    public interface Result {
        void onWritten();

        void onFailed(String reason);
    }

    public static void write(
            PrintDocumentAdapter adapter,
            PrintAttributes attributes,
            ParcelFileDescriptor out,
            CancellationSignal signal,
            Result result) {
        adapter.onStart();
        adapter.onLayout(null, attributes, signal, new PrintDocumentAdapter.LayoutResultCallback() {
            @Override
            public void onLayoutFinished(PrintDocumentInfo info, boolean changed) {
                adapter.onWrite(new PageRange[] {PageRange.ALL_PAGES}, out, signal, new PrintDocumentAdapter.WriteResultCallback() {
                    @Override
                    public void onWriteFinished(PageRange[] pages) {
                        adapter.onFinish();
                        if (pages != null && pages.length > 0) {
                            result.onWritten();
                        } else {
                            result.onFailed("No pages were written");
                        }
                    }

                    @Override
                    public void onWriteFailed(CharSequence error) {
                        adapter.onFinish();
                        result.onFailed(String.valueOf(error));
                    }

                    @Override
                    public void onWriteCancelled() {
                        adapter.onFinish();
                        result.onFailed("Cancelled");
                    }
                });
            }

            @Override
            public void onLayoutFailed(CharSequence error) {
                adapter.onFinish();
                result.onFailed(String.valueOf(error));
            }

            @Override
            public void onLayoutCancelled() {
                adapter.onFinish();
                result.onFailed("Cancelled");
            }
        }, new Bundle());
    }
}
