import { runInTransaction } from '../Database/db.js';

export class JobError extends Error {
  constructor(message, status = 400) {
    super(message);
    this.status = status;
  }
}

const DEFAULT_TASK_COOLDOWN_MS = 15_000;

export function createJobService(db, { taskCooldownMs = DEFAULT_TASK_COOLDOWN_MS } = {}) {
  const lastCompletion = new Map(); // `${characterId}:${jobCode}` -> timestamp

  function listJobsWithProgress(userId, characterId) {
    const ch = db.prepare('SELECT id FROM characters WHERE id = ? AND user_id = ?').get(characterId, userId);
    if (!ch) throw new JobError('Character not found or unauthorized.', 404);
    return db.prepare(`
      SELECT j.*, COALESCE(jp.xp, 0) AS xp, COALESCE(jp.level, 1) AS level, COALESCE(jp.completed_tasks, 0) AS completed_tasks
      FROM jobs j
      LEFT JOIN job_progress jp ON jp.job_id = j.id AND jp.character_id = ?
      WHERE j.is_active = 1
      ORDER BY j.id ASC
    `).all(characterId);
  }

  function completeTask(userId, { characterId, jobCode }) {
    const ch = db.prepare('SELECT id, cash FROM characters WHERE id = ? AND user_id = ?').get(characterId, userId);
    if (!ch) throw new JobError('Character not found or unauthorized.', 404);
    const job = db.prepare('SELECT * FROM jobs WHERE code = ? AND is_active = 1').get(String(jobCode || ''));
    if (!job) throw new JobError('Job not found.', 404);

    const cooldownKey = `${characterId}:${job.code}`;
    const lastTs = lastCompletion.get(cooldownKey) || 0;
    const nowMs = Date.now();
    if (nowMs - lastTs < taskCooldownMs) {
      throw new JobError('Task cooldown active. Finish another route before claiming again.', 429);
    }

    return runInTransaction(db, () => {
      const existing = db.prepare('SELECT * FROM job_progress WHERE character_id = ? AND job_id = ?').get(characterId, job.id);
      const currentLevel = existing?.level || 1;
      if (currentLevel < job.min_level) {
        throw new JobError(`Requires level ${job.min_level} for this job.`, 403);
      }

      const newXp = (existing?.xp || 0) + 25;
      const newLevel = 1 + Math.floor(newXp / 100);
      const newTasks = (existing?.completed_tasks || 0) + 1;
      const salary = job.base_salary + (newLevel - 1) * 35;
      const now = new Date().toISOString();

      db.prepare(`
        INSERT INTO job_progress (character_id, job_id, xp, level, completed_tasks, updated_at)
        VALUES (?, ?, ?, ?, ?, ?)
        ON CONFLICT(character_id, job_id) DO UPDATE SET
          xp = excluded.xp, level = excluded.level, completed_tasks = excluded.completed_tasks, updated_at = excluded.updated_at
      `).run(characterId, job.id, newXp, newLevel, newTasks, now);

      db.prepare('UPDATE characters SET cash = cash + ?, job_id = ?, updated_at = ? WHERE id = ?')
        .run(salary, job.id, now, characterId);

      db.prepare(`
        INSERT INTO transactions (tx_type, from_character_id, to_character_id, amount, currency_pool, description, created_at)
        VALUES ('salary', NULL, ?, ?, 'cash', ?, ?)
      `).run(characterId, salary, `Job completed: ${job.code}`, now);

      lastCompletion.set(cooldownKey, nowMs);
      return {
        jobCode: job.code,
        salaryPaid: salary,
        xp: newXp,
        level: newLevel,
        completedTasks: newTasks,
        newCash: ch.cash + salary,
      };
    });
  }

  return { listJobsWithProgress, completeTask };
}
