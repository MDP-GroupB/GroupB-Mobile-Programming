// Builders for attendance records, exactly as the scanner should upload them.
// Each test changes one field to try one way of cheating.
import { serverTimestamp, Timestamp } from 'firebase/firestore';
import { slotCode } from './setup.mjs';

const SLOT_MS = 20_000;     // 20 seconds

/** The 20-second slot that is live right now, counted from check-in opening (T-10 min). */
export const currentSlot = (times, now = Date.now()) => Math.floor((now - times.opensMillis) / SLOT_MS);

/** A correct QR scan of `uid`'s pass, saved by `scannerUid`. `change` replaces or adds fields. */
export function qrRecord(times, scannerUid, change = {}, uid = 'student1') {
  const now = Date.now();
  const slot = currentSlot(times, now);
  return {
    userId: uid, studentName: 'Student One', maskedId: '203***11',
    method: 'qr', slot, code: slotCode(uid, slot),
    scannedAt: Timestamp.fromMillis(now), uploadedAt: serverTimestamp(),
    scannedBy: scannerUid, points: 2, eventEnd: times.end, status: 'verified',
    ...change,
  };
}

/** A correct manual entry (no pass, C9) for `uid`, saved by `scannerUid`. */
export function manualRecord(times, scannerUid, change = {}, uid = 'student1') {
  return {
    userId: uid, studentName: 'Student One', maskedId: '203***11',
    method: 'manual', reason: 'Phone battery died', idCheckMethod: 'Student card checked',
    scannedAt: Timestamp.fromMillis(Date.now()), uploadedAt: serverTimestamp(),
    scannedBy: scannerUid, points: 2, eventEnd: times.end, status: 'needs_review',
    ...change,
  };
}