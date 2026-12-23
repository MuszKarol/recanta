import { recall } from '../../../testing/recalls';
import {
  availableActions,
  breachDeadline,
  hoursLeft,
  missingRoles,
  parseIds,
  stepIndex,
} from './recall-rules';

describe('recall rules', () => {
  it('lists the roles still needed for the severity', () => {
    const r = recall({
      approvals: [{ actorId: 'stefan', role: 'STEWARD', approvedAt: '2026-12-01T11:00:00Z' }],
    });
    expect(missingRoles(r)).toEqual(['SPACE_OWNER']);
    expect(missingRoles(recall({ severity: 'CRITICAL' }))).toEqual(['STEWARD', 'DPO']);
  });

  it('never offers approval to the person who opened the recall', () => {
    expect(availableActions(recall(), 'olga').approve).toBe(false);
    expect(availableActions(recall(), 'stefan').approve).toBe(true);
  });

  it('offers approval once per person', () => {
    const r = recall({
      approvals: [{ actorId: 'stefan', role: 'STEWARD', approvedAt: '2026-12-01T11:00:00Z' }],
    });
    expect(availableActions(r, 'stefan').approve).toBe(false);
  });

  it('allows cancelling only before approval and closing only after notifying', () => {
    expect(availableActions(recall({ status: 'OPENED' }), 'x').cancel).toBe(true);
    expect(availableActions(recall({ status: 'CONTAINED' }), 'x').cancel).toBe(false);
    expect(availableActions(recall({ status: 'MONITORING' }), 'x').close).toBe(true);
    expect(availableActions(recall({ status: 'ASSESSED' }), 'x').close).toBe(false);
  });

  it('asks for notification approval once', () => {
    expect(availableActions(recall({ status: 'NOTIFYING' }), 'x').approveNotifications).toBe(true);
    expect(
      availableActions(recall({ status: 'NOTIFYING', notificationsApprovedBy: 'stefan' }), 'x')
        .approveNotifications,
    ).toBe(false);
  });

  it('runs the GDPR clock only for leaks, from awareness', () => {
    expect(breachDeadline(recall())).toBeNull();
    const deadline = breachDeadline(recall({ type: 'LEAK' }));
    expect(deadline?.toISOString()).toBe('2026-12-04T09:00:00.000Z');
    expect(hoursLeft(deadline!, new Date('2026-12-03T09:30:00Z'))).toBe(23);
    expect(hoursLeft(deadline!, new Date('2026-12-05T00:00:00Z'))).toBe(0);
  });

  it('places cancelled recalls after the dry run', () => {
    expect(stepIndex('OPENED')).toBe(0);
    expect(stepIndex('CLOSED')).toBe(6);
    expect(stepIndex('CANCELLED')).toBe(1);
  });

  it('splits pasted ids and drops duplicates', () => {
    expect(parseIds(' ver_1, ver_2\nver_1 ;ver_3 ')).toEqual(['ver_1', 'ver_2', 'ver_3']);
    expect(parseIds('  ')).toEqual([]);
  });
});
