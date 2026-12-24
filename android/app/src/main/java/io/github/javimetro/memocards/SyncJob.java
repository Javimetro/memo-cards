package io.github.javimetro.memocards;

import android.app.job.*;
import android.content.*;

/** Sends changes a moment after the last one, and looks for new cards every 3 hours. */
public class SyncJob extends JobService {
    private static JobInfo.Builder job(Context c, int id) { return new JobInfo.Builder(id, new ComponentName(c, SyncJob.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY).setPersisted(true); }
    static void soon(Context c) { c.getSystemService(JobScheduler.class).schedule(job(c, 1).setMinimumLatency(3000).setBackoffCriteria(30000, JobInfo.BACKOFF_POLICY_EXPONENTIAL).build()); }
    static void regular(Context c) { JobScheduler s = c.getSystemService(JobScheduler.class); if (s.getPendingJob(2) == null) s.schedule(job(c, 2).setPeriodic(3 * Rules.HOUR).build()); }

    @Override public boolean onStartJob(JobParameters p) {
        Store s = Store.get(this);
        s.work.execute(() -> { boolean again = s.sync(); jobFinished(p, again); });
        return true;
    }
    @Override public boolean onStopJob(JobParameters p) { return true; }
}
