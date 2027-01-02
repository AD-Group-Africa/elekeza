'use client';

import { useCallback, useEffect, useState } from 'react';
import { openDB } from 'idb';
import { useAuth } from '@/features/auth';
import { useOnlineStatus } from '@/hooks/useOnlineStatus';
import { getErrorStatus } from '@/lib/api';
import { newId } from '@/lib/newId';
import { quizApi } from './api';

type QueuedAction = {
  id: string;
  /** Who answered. On a shared device only this person's sign-in may send it. */
  userId: number;
  quizId: string;
  questionId: string;
  selectedOptionId: string;
  createdAt: string;
  attempts: number;
};

const DB_NAME = 'elekeza-offline';
const STORE_NAME = 'sync-queue';

async function queueDb() {
  return openDB(DB_NAME, 2, {
    upgrade(db) {
      if (!db.objectStoreNames.contains(STORE_NAME)) {
        db.createObjectStore(STORE_NAME, { keyPath: 'id' });
      }
    },
  });
}

/** The server will never accept this answer, for example because the quiz is already finished. */
function refusedForGood(error: unknown, attempts: number): boolean {
  const status = getErrorStatus(error);
  return [400, 404, 409, 422].includes(status ?? 0) || (status === 403 && attempts >= 3);
}

export function useOfflineSync() {
  const userId = Number(useAuth().user?.learnerId);
  const isOnline = useOnlineStatus();
  const [pendingCount, setPendingCount] = useState(0);
  const [syncError, setSyncError] = useState<string | null>(null);

  const refreshPendingCount = useCallback(async () => {
    const db = await queueDb();
    const all = (await db.getAll(STORE_NAME)) as QueuedAction[];
    setPendingCount(all.filter((a) => a.userId === userId).length);
  }, [userId]);

  const flushQueue = useCallback(async () => {
    if (!navigator.onLine) return;
    const db = await queueDb();
    const actions = ((await db.getAll(STORE_NAME)) as QueuedAction[]).filter((a) => a.userId === userId);
    for (const action of actions) {
      try {
        // The backend parses questionId as a Number — a string here would
        // 400 on flush and strand the queue forever. The idempotency key
        // makes a retried flush safe.
        await quizApi.answer(action.quizId, Number(action.questionId), action.selectedOptionId, undefined, action.id);
        await db.delete(STORE_NAME, action.id);
      } catch (error) {
        if (refusedForGood(error, action.attempts)) {
          await db.delete(STORE_NAME, action.id);
          continue;
        }
        await db.put(STORE_NAME, { ...action, attempts: action.attempts + 1 });
        setSyncError('Some learning activity could not be synchronized. It will retry when connectivity returns.');
        break;
      }
    }
    await refreshPendingCount();
  }, [refreshPendingCount, userId]);

  useEffect(() => {
    const online = () => {
      void flushQueue();
    };
    window.addEventListener('online', online);
    const init = async () => {
      await refreshPendingCount();
      if (navigator.onLine) await flushQueue();
    };
    void init();
    return () => {
      window.removeEventListener('online', online);
    };
  }, [flushQueue, refreshPendingCount]);

  const queueAnswer = useCallback(
    async (quizId: string, questionId: string, selectedOptionId: string) => {
      const db = await queueDb();
      const action: QueuedAction = {
        id: newId(),
        userId,
        quizId,
        questionId,
        selectedOptionId,
        createdAt: new Date().toISOString(),
        attempts: 0,
      };
      await db.put(STORE_NAME, action);
      await refreshPendingCount();
      if (navigator.onLine) await flushQueue();
      return action.id;
    },
    [flushQueue, refreshPendingCount, userId],
  );

  return { isOnline, pendingCount, syncError, queueAnswer, flushQueue };
}
