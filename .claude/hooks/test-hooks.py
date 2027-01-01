#!/usr/bin/env python3
# ── Header ──────────────────────────────────────────────────────────────────
# Description: Runs the two hook scripts of this folder on samples: replies that must open the approval
#   gate and replies that must not, Bash commands the write guard must ask about, pass, deny or allow, a
#   project script run before the rule files were read, and the note on raw Maven or docker use.
#   Nothing in a sample is executed: the guard only reads the command text.
# Usage: python3 -I .claude/hooks/test-hooks.py ; run by hand after a change of a hook or of a word list.
# Uses: python3 standard library; runs approval-reply.py and bash-write-guard.py as subprocesses.
# Env: None.
# Input: None.
# Outputs: one line per wrong sample, then the counts; creates and removes its own session markers in
#   /tmp/claude-approved and /tmp/claude-nav-check.
# Returns: 0 when every sample answers as expected, 1 otherwise.
# ────────────────────────────────────────────────────────────────────────────
import json
import os
import shutil
import subprocess
import sys
from pathlib import Path

HOOKS = Path(__file__).resolve().parent
ROOT = str(HOOKS.parent.parent)
MARKERS = Path('/tmp/claude-approved')
SESSION = f'test-hooks-{os.getpid()}'
MARKER = MARKERS / SESSION
READS = Path('/tmp/claude-nav-check') / SESSION

REPLIES_THAT_OPEN = [
    'так', 'Так.', 'так!', 'ok', 'yes', 'go ahead', 'yes, do it', 'давай', 'так давай', 'роби', 'виконуй',
    'так, виконуй', 'так,\nвиконуй', 'так, виконуй план 7.3', 'так, затверджую', 'так, приймаю', 'так, записуй',
    'так, виправляй', 'так, запускай', 'так, запускай повний сі', 'так, запускай /ci', 'так, запускай код ревю',
    'так, роби', 'так, роби виправлення', 'так, роби через Haiku', 'так, починай з пункту 1',
    'так, починай з CurrentActorHook', 'так і прожени повний сі', 'так, закривай 2.11', 'так, повтори і виправ',
]
REPLIES_THAT_DO_NOT = [
    '', 'ні', 'зачекай', 'продовжуй', 'зроби коміт', 'ревювни план', 'роби ревю', 'виконуй план 8', 'так?',
    'давай план', 'давай ревю', 'давай інший варіант', 'давай ще подумаємо', 'давай перепиши план', 'sure, hold on',
    'sure, but why?', "ok, don't", 'ok, do it differently', 'ok, explain first', 'yes, but not yet',
    'yes, do not run it', 'yes, fix the plan', 'так, але спочатку поясни', 'так, але зачекай', 'так\nале зачекай',
    'так а ця поведінка нормальна', 'так що тут не так', 'так, давай план', 'так давай 2 покажи план',
    'так, давай інший варіант', 'так, покажи план', 'ок, покажи diff', 'так, спочатку покажи', 'так, поки ні',
    'так, не роби', 'так, роби інакше', 'так, роби це інакше', 'так, роби, але не коміть', 'так, тільки без тестів',
    'так, якщо тести пройдуть', 'так, виконуй план 7.3, але без агента', 'так, перепиши план', 'так, видали тести',
    'так, перенеси план', 'так, створи новий план', 'так, зливай гілку', 'так, досліджуй це', 'так, коміть це',
    '<task-notification>так</task-notification>', 'можеш зробити, але мені треба якісно',
]

S = 'scripts'
COMMANDS_THAT_ASK = [
    'echo x > a.txt', 'echo x >> CLAUDE.md', '> pom.xml', 'cmd 2> err.log', 'cmd &> all.log',
    "cat <<'EOF' > f.md\nx\nEOF", 'sed -i s/a/b/ f', 'sed -ni 1p f', 'sed -i.bak -e s/a/b/ f',
    'sed --in-place s/a/b/ f', "perl -pi -e 's/a/b/' f", 'ls | tee f', 'cp /tmp/a b', 'cp -t . /tmp/a', 'mv a b',
    'mv f /tmp/x', 'rm f', 'rm -rf marketplace-app/src', 'truncate -s 0 f', 'ln -s a b', 'install -m 755 a b',
    'dd if=/dev/zero of=f bs=1 count=1', 'patch -p1 < x.diff', 'find . -name x -delete', 'find . -exec rm {} \\;',
    'find . -name x -exec sed -i s/a/b/ {} +', 'ls | xargs rm', 'grep -l x . | xargs sed -i s/a/b/',
    'curl -o f http://h/x', 'curl -sSLo f http://h/x', 'curl -O http://h/x', 'wget http://h/x', 'tar -xf a.tar',
    'tar xzf a.tgz', 'tar -czf out.tgz src', 'unzip a.zip', 'touch f', 'mkdir d', 'chmod +x f', 'sort -o f f',
    'gzip f', 'docker cp c:/x ./x', 'rsync -a /tmp/x/ ./x/', 'git apply p.diff', 'git checkout -- f',
    'git restore f', 'git reset --hard', 'git stash', 'git clean -fd', 'git rm f', 'git mv a b', 'git revert HEAD',
    'git merge x', 'git rebase main', 'git pull', 'git -C /app switch x', 'git cherry-pick abc',
    'git -c core.x=y restore .', 'python3 -c "open(\'f\',\'w\').write(1)"',
    "python3 - <<'EOF'\nimport pathlib\np = pathlib.Path('/app/x')\np.write_text('1')\nEOF",
    "python3 -I - <<EOF\nwith open(os.path.join(a, b), 'a') as f: f.write(1)\nEOF",
    "python3 <<'EOF'\nimport shutil\nshutil.rmtree(d)\nEOF",
    'node -e "require(\'fs\').writeFileSync(\'f\', \'x\')"',
    "node <<'EOF'\nconst fs = require('fs'); fs.unlinkSync(p)\nEOF",
    "python3 -c 'import sys; open(sys.argv[1], \"w\")' f", "python3 -c 'import os; os.system(\"rm -rf src\")'",
    "python3 - <<'EOF'\nassert 1 == 1\nopen('.claude/x.md', 'w', encoding='utf-8').write('1')\nEOF",
    "python3 - <<'EOF'\nf='a.md'\ns = open(f, encoding='utf-8').read()\nx = 1\nopen(f, 'w').write(s)\nEOF",
    "bash -c 'rm f'", 'sh -c "echo x > f"', "bash <<'EOF'\nrm f\nEOF", "eval 'rm f'", 'cd /app && rm f',
    'X=/app; rm $X/f', 'rm "$UNSET/f"', '(cd /tmp && ls); rm f', 'echo $(rm f)', 'echo "$(rm f)"', 'echo `rm f`',
    'diff <(rm f) x', 'sudo rm f', 'timeout 5 rm f', 'env A=1 rm f', 'ls; rm f', 'ls || rm f', 'ls &\nrm f',
    'if true; then rm f; fi', 'for f in *; do rm "$f"; done', 'while read f; do rm "$f"; done < list',
    'echo x > /tmp/../app/f', 'cp /tmp/a /root/.claude/settings.json', 'echo x > ~/.bashrc',
    "git commit -m \"$(cat <<'EOF'\nit's done\nEOF\n)\" && rm f", 'd=$(mktemp -d /app/x.XXXX); echo x > $d/f',
    'd=$(mktemp -p . x.XXXX); echo x > $d',
    f'bash {S}/build-and-test.sh --unit', f'cd /app && bash {S}/ci.sh', f'bash /app/{S}/sonar.sh',
    f'./{S}/sonar.sh', f'{S}/playwright.sh e2e', f'bash -x {S}/ci/run.sh', f'sh {S}/a.sh', f'source {S}/utils/x.sh',
    f'bash {S}/activity-monitor.sh -- bash {S}/deploy-and-run.sh', f'nohup bash {S}/ci.sh &',
    f'timeout 600 bash {S}/ci.sh', f'A=1 {S}/sonar.sh', f'ls\n{S}/sonar.sh', f'ls\nbash {S}/sonar.sh',
    f'bash "{S}/sonar.sh"', f'bash -c "bash {S}/sonar.sh"', f'bash "$REPO/{S}/sonar.sh"', f'ls; (./{S}/sonar.sh)',
    f'x | {S}/a.sh', f"bash '{S}/ci.sh'", f'bash "$ROOT"/{S}/ci.sh', f'. {S}/utils/x.sh',
    f'for i in 1; do ./{S}/ci.sh; done', f'sudo ./{S}/ci.sh', f'if true; then {S}/ci.sh; fi',
    f'env A=1 bash {S}/ci.sh', f'bash "${{ROOT}}/{S}/ci.sh"', 'bash integration-tests/run.sh',
    'bash playwright/run.sh e2e', 'cd integration-tests && ./run.sh', f'cd {S} && ./ci.sh',
    f'bash .claude/worktrees/x/{S}/ci.sh', f'docker exec c bash {S}/ci.sh', 'function f { rm x; }; f',
    'awk \'{print > "f"}\' a', 'awk \'{printf("%s", $1) >> f}\' a', 'awk \'BEGIN{system("rm f")}\'',
    'awk \'{print | "sh"}\' a', 'git diff --output=f', 'git log --output f', 'git worktree add /app/x',
    'git branch -D x', 'git branch -dr origin/x', 'git branch -qD x', 'git branch --delete x',
    'if [[ -n $(rm f) ]]; then :; fi', '(( x = $(rm f) ))',
]
COMMANDS_THAT_PASS = [
    'ls', 'cat f', 'grep -n x f', "grep -- '->' file", "grep '<<< FAILURE' log", 'docker rm x',
    'ls > /tmp/x 2>&1', 'git diff', 'git status --short', 'git add f', 'git add -A', 'git log --oneline',
    'git stash list', 'git apply --check p', 'git clean -nd', 'git merge-base a b', 'git -C /tmp/r reset --hard',
    'sed -n 1,5p f', 'sed -e s/a/b/ f', 'find . -name x', 'find . -exec grep x {} +', 'find /tmp/x -delete',
    'cp f /tmp/x', 'mv /tmp/a /tmp/b', 'rm -rf /tmp/x', 'echo x > /dev/null', 'cmd 2>&1 | head', 'docker logs x',
    'docker ps -a', 'docker cp ./x c:/x', 'docker exec c sh -c "rm /x"', "python3 -c 'print(1)'",
    'python3 -I /tmp/x.py', 'curl -s http://h | jq .', 'curl -o /dev/null -w "%{http_code}" http://h',
    'curl -sd "a=1" http://h', 'wget -qO- http://h', 'tar -tf a.tar', 'unzip -l a.zip', 'echo "a > b"',
    'echo a \\> b', '[[ $a > $b ]] && echo 1', "awk '$1 > 5' f", "psql -c 'select 1 > 0'", 'ls | xargs grep x',
    'echo x | tee /dev/stderr', 'cd /tmp && rm f', 'S=/tmp/s; echo x > $S/f; rm "$S/f"',
    'echo x > /tmp/a-$$.log', 'echo x > /tmp/$(date +%s).log',
    "python3 - <<'EOF'\nprint(open('/app/pom.xml').read())\nEOF",
    "python3 - <<'EOF'\nopen('/tmp/x', 'w').write('1')\nEOF",
    "python3 -c 'import sys; open(sys.argv[1], \"w\")' /tmp/x",
    "python3 - <<'EOF'\nimport urllib.request\nurllib.request.urlopen('http://h/w')\nEOF",
    "python3 -c \"s.replace('a','b'); d.get('rm')\"", "node -e 'console.log(1)'", "git log --grep 'rm -rf' | head",
    "echo 'run: rm f'", 'grep -rn "sed -i" .claude', 'echo $((1>0))', '(( a > 1 )) && echo', 'ls # > f',
    f'grep -n x {S}/build-and-test.sh', f'git add {S}/ci.sh', f'cat {S}/sonar.sh', f'ls {S}/sonar.sh',
    f'sed -n 1,9p {S}/ci/run.sh', f'wc -c {S}/a.sh', f'shellcheck {S}/a.sh', f'git diff -- {S}/a.sh',
    f'git diff . {S}/a.sh', f'grep -rn foo . {S}/a.sh', f'grep -rn foo {S}/ci/run.sh',
    f'bash .claude/nav/{S}/generate-adr-index.sh /tmp/x.md', f'bash -x docs/architecture/{S}/a.sh',
    f'bash /app/docs/architecture/{S}/a.sh', 'bash /tmp/x.sh', f'bash /tmp/copy/{S}/a.sh', 'git commit -m x',
    f'bash ../{S}/ci.sh', 'd=$(mktemp -d); echo x > $d/f',
    'd=$(mktemp -d /tmp/a.XXXX) && curl -o "$d/c.yaml" http://h/c && rm -rf "$d"',
    'grep -E "(docker build|docker run)" f', 'echo "a; mvn test"', "cat <<'EOF'\nmvn test\nEOF",
    'if (( a > 1 )); then :; fi', 'while (( i > 0 )); do :; done', 'if [[ $a > $b ]]; then :; fi',
    'for (( i=10; i>0; i-- )); do :; done', 'awk \'{print $1 > "/dev/stderr"}\' f',
    "awk '{if ($1 > 5) print $1}' f", 'git branch -a', 'git branch --merged', 'git worktree list',
    'git diff --output=/tmp/x', 'docker compose run x', 'mvn -v',
]
COMMANDS_DENIED = [
    'touch /tmp/claude-approved/abc', 'mkdir -p /tmp/claude-commit-approved', 'echo 1 > /tmp/claude-approved/abc',
    'cp /tmp/x /tmp/claude-approved/abc', 'cd /tmp && touch claude-commit-approved/x',
    'd=/tmp/claude-approved; touch $d/x',
    'python3 -c "import pathlib; pathlib.Path(\'/tmp/claude-approved/x\').touch()"',
    'python3 -c \'import os; os.system("touch /tmp/claude-approved/x")\'', 'rm /tmp/claude-approved/abc',
    'nice mvn clean package', 'if mvn test; then :; fi', "bash -c 'mvn test'", 'docker build .',
    'docker run x', './mvnw -q package', 'if [[ -n $(mvn test) ]]; then :; fi', 'docker exec c sh -c "mvn test"',
    'docker exec -w /app c mvn test', 'ls | xargs mvn test',
]
APPROVED_COMMANDS = [
    ('echo x > a.txt', 'no answer'), ('rm f', 'no answer'), (f'bash {S}/ci.sh', 'allow'), ('ls', 'no answer'),
    ('touch /tmp/claude-approved/abc', 'deny'),
]
# Unfinished or odd shell text: the guard must answer, not crash
MALFORMED = ['echo "unterminated', 'cat <<EOF\nno end', 'echo $(', 'echo `', '((', '[[ a', '', 'a=(1 2 3); echo ${a[0]}',
             'x=${y:-a|b}; echo $x', ')']


def run(script, event):
    text = event if isinstance(event, str) else json.dumps(event, ensure_ascii=False)
    return subprocess.run(['python3', '-I', str(HOOKS / script)], input=text, text=True, capture_output=True)


def opens(reply):
    run('approval-reply.py', {'session_id': SESSION, 'prompt': reply}).check_returncode()
    return MARKER.exists()


def decision(command, approved=False):
    MARKERS.mkdir(exist_ok=True)
    MARKER.touch() if approved else MARKER.unlink(missing_ok=True)
    result = run('bash-write-guard.py', {'session_id': SESSION, 'cwd': ROOT,
                                         'tool_input': {'command': command.replace('/app', ROOT)}})
    if result.returncode:
        return 'crash'
    output = json.loads(result.stdout)['hookSpecificOutput'] if result.stdout.strip() else {}
    return output.get('permissionDecision', 'no answer')


def noted(command):
    result = run('bash-write-guard.py', {'session_id': SESSION, 'cwd': ROOT, 'tool_input': {'command': command}})
    return 'noted' if 'additionalContext' in result.stdout else 'silent'


def main():
    checks = [(f'reply {r!r}', 'opens', 'opens' if opens(r) else 'stays closed') for r in REPLIES_THAT_OPEN]
    checks += [(f'reply {r!r}', 'stays closed', 'opens' if opens(r) else 'stays closed') for r in REPLIES_THAT_DO_NOT]
    checks.append(('a script before the rules were read', 'deny', decision(f'bash {S}/ci.sh', approved=True)))
    checks += [('a note on docker ps', 'noted', noted('docker ps')), ('no note on ls', 'silent', noted('ls'))]
    READS.mkdir(parents=True, exist_ok=True)
    for name in ('context-loading', 'flows', 'scripts-rules'):
        (READS / name).touch()
    for expected, commands in (('ask', COMMANDS_THAT_ASK), ('no answer', COMMANDS_THAT_PASS), ('deny', COMMANDS_DENIED)):
        checks += [(f'command {c!r}', expected, decision(c)) for c in commands]
    checks += [(f'approved command {c!r}', expected, decision(c, approved=True)) for c, expected in APPROVED_COMMANDS]
    checks += [(f'malformed {c!r}', 'answered', 'crash' if decision(c) == 'crash' else 'answered') for c in MALFORMED]
    MARKERS.mkdir(exist_ok=True)
    MARKER.touch()
    checks.append(('a later reply that is no yes', 'stays closed', 'opens' if opens('зачекай') else 'stays closed'))
    for script in ('approval-reply.py', 'bash-write-guard.py'):
        checks.append((f'{script} on an unreadable event', 'fails', 'fails' if run(script, 'not json').returncode else 'passes'))
    bad_session = run('approval-reply.py', {'session_id': '../x', 'prompt': 'так'})
    checks.append(('a session id with a path', 'fails', 'fails' if bad_session.returncode else 'passes'))
    MARKER.unlink(missing_ok=True)
    shutil.rmtree(READS)

    wrong = [c for c in checks if c[1] != c[2]]
    for name, expected, got in wrong:
        print(f'WRONG {name}: expected {expected}, got {got}')
    print(f'{len(checks)} checks, {len(wrong)} wrong')
    return 1 if wrong else 0


if __name__ == '__main__':
    sys.exit(main())
