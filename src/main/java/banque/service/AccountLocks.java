package banque.service;

import banque.model.Account;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

public class AccountLocks {
    private static final ConcurrentHashMap<Long, ReentrantLock> LOCKS = new ConcurrentHashMap<>();

    private ReentrantLock lockFor(long id) {
        return LOCKS.computeIfAbsent(id, k -> new ReentrantLock());
    }

    public boolean lockBoth(Account a, Account b) {
        //check if we are locking the same account twice if yes return false
        if (a == null || b == null || a.getId() == b.getId()) {
            return false;
        }
        // putting the id in order just to keep them easy manipulate both in lock and unlock.
        ReentrantLock lock1 = lockFor(Math.min(a.getId(), b.getId()));
        ReentrantLock lock2 = lockFor(Math.max(a.getId(), b.getId()));

        try {
            // lock the first one if possible.
            if (!lock1.tryLock(2000, TimeUnit.MILLISECONDS)) {
                return false;
            }
            try {
                //lock the second one after one is locked
                if (lock2.tryLock(2000, TimeUnit.MILLISECONDS)) {
                    return true;
                }
                //if the second one didn't pass the first one is unlocked
                lock1.unlock();
                return false;
            } catch (InterruptedException e) {
                lock1.unlock();
                Thread.currentThread().interrupt();//lock2
                return false;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();//lock1
            return false;
        }
    }


    public void unlockBoth(Account a,Account b) {
        // Release both locks. Call only if lockBoth returned true
        if (a != null && b != null && a.getId() != b.getId()) {
            lockFor(Math.max(a.getId(), b.getId())).unlock();
            lockFor(Math.min(a.getId(), b.getId())).unlock();
        }


    }

}
