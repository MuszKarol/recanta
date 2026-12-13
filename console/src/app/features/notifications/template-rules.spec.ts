import { templateProblems } from './template-rules';

describe('templateProblems', () => {
  it('accepts a template with known placeholders and the read link', () => {
    expect(
      templateProblems('Recall {{ recallId }}', 'Reason: {{reason}}\nConfirm: {{readLink}}'),
    ).toEqual([]);
  });

  it('reports every rule the server would refuse', () => {
    expect(templateProblems('', 'Hello {{name}} {{name}}')).toEqual([
      'Subject must be one line of 1 to 200 characters',
      'Unknown placeholder {{name}}',
      'Body must contain {{readLink}}',
    ]);
  });

  it('does not accept the read link in the subject alone', () => {
    expect(templateProblems('{{readLink}}', 'No link here')).toEqual([
      'Body must contain {{readLink}}',
    ]);
  });
});
