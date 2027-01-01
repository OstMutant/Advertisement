#!/usr/bin/env python3
# ── Header ──────────────────────────────────────────────────────────────────
# Description: PreToolUse hook for Bash. Without the approval marker of the session it asks before a
#   command that writes a file outside /tmp and /dev or runs a project script (scripts/**/*.sh,
#   playwright/run.sh, integration-tests/run.sh); with the marker it allows a project script run.
#   It denies a command that writes into an approval marker folder, a raw docker build or run, a Maven
#   build goal, and a project script run before the rule files were read; other raw Maven or docker use
#   gets a note. It reads command position, redirects, the write calls of inline python or node code and
#   of awk programs, and the command of a docker exec. It is a reminder, not a security boundary: it
#   does not see inside a script file the command runs or a program it starts.
# Usage: run by Claude Code with the hook event as JSON on stdin; no arguments.
# Uses: python3 standard library.
# Env: HOME, to resolve a home-relative target.
# Input: the hook event on stdin (session_id, cwd, tool_input.command), the marker
#   /tmp/claude-approved/<session_id> and the reading markers
#   /tmp/claude-nav-check/<session_id>/{context-loading,flows,scripts-rules}.
# Outputs: a permission decision (deny, ask or allow), the note on raw Maven or docker use, or both, as
#   JSON on stdout; nothing when the command takes the normal permission flow without a note.
# Returns: 0; non-zero for an unreadable event, after which the caller asks.
# ────────────────────────────────────────────────────────────────────────────
import json
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
MARKERS = '/tmp/claude-approved'
MARKER_DIRS = (MARKERS, '/tmp/claude-commit-approved')
READ_MARKERS = '/tmp/claude-nav-check'
REQUIRED_READS = ('context-loading', 'flows', 'scripts-rules')
RAW_TOOLS = ('mvn', 'mvnw', 'docker')
MAVEN_GOAL = re.compile(r'\b(compile|test|clean|package)\b')
DOCKER_EXEC_VALUE_FLAGS = ('-e', '--env', '--env-file', '-u', '--user', '-w', '--workdir', '--detach-keys')
BLOCKED_RAW = ('BLOCKED: raw docker build/run and mvn compile/test/clean/package are not allowed; use a project '
               'script (scripts/deploy-and-run.sh, scripts/ci.sh, scripts/build-and-test.sh), see the Scripts rules')
UNREAD_RULES = ('scripts/*.sh invocation BLOCKED -- Read .claude/nav/context-loading.md, .claude/nav/flows.md and '
                '.claude/rules/scripts.md first (per rules.md), then retry')
RAW_NOTE = ('Raw mvn/mvnw/docker command detected -- check the Scripts rules (.claude/rules/scripts.md, section '
            'Scripts) before running this directly.')
RAW_CONTEXT = ('This Bash command invokes mvn/mvnw/docker directly rather than via scripts/*.sh. Re-check the '
               'Scripts rules (.claude/rules/scripts.md, section Scripts) for whether a project script should be '
               'used instead before proceeding.')
PROJECT_SCRIPT = re.compile(r'(scripts/[A-Za-z0-9_./-]+|playwright/run|integration-tests/run)\.sh')
UNKNOWN = '\x01'
QUOTED_DOLLAR = '\x02'
ASSIGNMENT = re.compile(r'[A-Za-z_][A-Za-z0-9_]*\+?=')
PREFIXES = {'do', 'then', 'else', 'elif', 'if', 'while', 'until', '!', '{', '}', 'nohup', 'time', 'exec',
            'command', 'builtin', 'sudo', 'env', 'nice', 'stdbuf', 'timeout', 'setsid', 'ionice'}
PREFIX_VALUE_FLAGS = {'sudo': ('-u', '-g'), 'nice': ('-n',), 'timeout': ('-s', '-k', '--signal', '--kill-after'),
                      'env': ('-u', '-C'), 'ionice': ('-c', '-n')}
GIT_WRITES = {'apply', 'checkout', 'switch', 'restore', 'reset', 'clean', 'stash', 'rm', 'mv', 'revert', 'merge',
              'rebase', 'pull', 'cherry-pick', 'am'}
PYTHON_WRITES = [re.compile(p) for p in (
    r'\.write_(text|bytes)\s*\(',
    r'\bos\.(remove|unlink|rename|renames|replace|rmdir|mkdir|makedirs|removedirs|truncate|symlink|link|chmod|chown)\s*\(',
    r'\bshutil\.(copy|copy2|copyfile|copytree|move|rmtree|make_archive|unpack_archive)\s*\(',
    r'\.(unlink|rmdir|mkdir|touch|symlink_to|hardlink_to|rename)\s*\(',
    r'\b(ZipFile|tarfile\.open)\s*\([^)]*[\'"][wax]',
    r'\binplace\s*=\s*True')]
NODE_WRITES = re.compile(
    r'\b(writeFile|writeFileSync|appendFile|appendFileSync|createWriteStream)\s*\(|'
    r'(\bfs|\bfsp|\bpromises|require\([\'"](node:)?fs(/promises)?[\'"]\))\s*\.\s*(rm|rmSync|unlink|unlinkSync|rename|'
    r'renameSync|mkdir|mkdirSync|rmdir|rmdirSync|copyFile|copyFileSync|cp|cpSync|truncate|truncateSync|symlink|'
    r'symlinkSync|chmod|chmodSync)\s*\(')
STRING_LITERAL = re.compile(r'(?s)("""|\'\'\')(.*?)\1|(["\'`])((?:\\.|(?!\3)[^\\\n])*)\3')
PATH_LIKE = re.compile(r'(~|\.{1,2})?/[^\s<>|"\']+|[\w.@-]+(/[\w.@*-]+)+/?|'
                       r'[\w.-]+\.(java|md|sh|py|js|json|ya?ml|xml|properties|txt|css|html|sql|toml|bat|log|csv)')


class Command:
    def __init__(self):
        self.words = []
        self.redirects = []
        self.stdin = []


def skip_heredocs(text, i, pending):
    """Reads the bodies of the pending heredocs, starting at a line start."""
    for command, delimiter, strip_tabs in pending:
        body = []
        while i < len(text):
            end = text.find('\n', i)
            end = len(text) if end < 0 else end
            line = text[i:end]
            i = end + 1
            if (line.lstrip('\t') if strip_tabs else line) == delimiter:
                break
            body.append(line)
        if command is not None:
            command.stdin.append('\n'.join(body))
    pending.clear()
    return i


def closing_paren(text, i):
    """Index of the parenthesis closing the one before i, quotes and heredocs respected."""
    depth, pending = 1, []
    while i < len(text):
        c = text[i]
        if c == '\\':
            i += 2
            continue
        if c == "'":
            end = text.find("'", i + 1)
            i = len(text) if end < 0 else end + 1
            continue
        if c == '"':
            i += 1
            while i < len(text) and text[i] != '"':
                i += 2 if text[i] == '\\' else 1
            i += 1
            continue
        heredoc = re.compile(r'<<(-?)[ \t]*(\\?)([\'"]?)([A-Za-z_][A-Za-z0-9_]*)\3').match(text, i)
        if heredoc and text[i - 1] != '<':
            pending.append((None, heredoc.group(4), bool(heredoc.group(1))))
            i = heredoc.end()
            continue
        if c == '\n' and pending:
            i = skip_heredocs(text, i + 1, pending)
            continue
        if c == '(':
            depth += 1
        elif c == ')':
            depth -= 1
            if depth == 0:
                return i
        i += 1
    return len(text)


def substitution(text, i, items):
    """Parses the $(...) or `...` starting at i into items and returns the index after it."""
    if text[i] == '`':
        end = i + 1
        while end < len(text) and text[end] != '`':
            end += 2 if text[end] == '\\' else 1
        items.extend(parse(text[i + 1:end]))
        return end + 1
    if text.startswith('$((', i):
        end = text.find('))', i + 3)
        return len(text) if end < 0 else end + 2
    end = closing_paren(text, i + 2)
    items.extend(parse(text[i + 2:end]))
    return end + 1


def substituted_value(text, i):
    """What is known of a substitution's output: mktemp without another folder stays under /tmp."""
    match = re.match(r'\$\(\s*mktemp((\s+(-[dqu]+|/tmp/[^\s)]*))*)\s*\)', text[i:])
    return '/tmp/' + UNKNOWN if match else UNKNOWN


def substitutions(text, items):
    """Parses the command substitutions of a test or arithmetic span, which is not read as a command."""
    i = 0
    while i < len(text):
        if text[i] == "'":
            end = text.find("'", i + 1)
            i = len(text) if end < 0 else end + 1
        elif text[i] == '\\':
            i += 2
        elif text[i] == '`' or text.startswith('$(', i) and not text.startswith('$((', i):
            i = substitution(text, i, items)
        else:
            i += 1


def opens_command(words):
    return all(w in PREFIXES or w == 'for' for w in words)


def read_word(text, i, items):
    """Reads one shell word from i; returns its dequoted value and the index after it."""
    value = []
    while i < len(text):
        c = text[i]
        if c in ' \t\n;&|()<>':
            break
        if c == "'":
            end = text.find("'", i + 1)
            end = len(text) if end < 0 else end
            value.append(text[i + 1:end].replace('$', QUOTED_DOLLAR))
            i = end + 1
        elif c == '"':
            i += 1
            while i < len(text) and text[i] != '"':
                if text[i] == '\\' and text[i + 1:i + 2] in ('"', '\\', '`', '$'):
                    value.append(text[i + 1].replace('$', QUOTED_DOLLAR))
                    i += 2
                elif text.startswith('$(', i) or text[i] == '`':
                    value.append(substituted_value(text, i))
                    i = substitution(text, i, items)
                else:
                    value.append(text[i])
                    i += 1
            i += 1
        elif c == '\\':
            value.append(text[i + 1:i + 2].replace('$', QUOTED_DOLLAR))
            i += 2
        elif text.startswith("$'", i):
            end = i + 2
            while end < len(text) and text[end] != "'":
                end += 2 if text[end] == '\\' else 1
            value.append(text[i + 2:end].replace('\\n', '\n').replace('$', QUOTED_DOLLAR))
            i = end + 1
        elif text.startswith('$(', i) or c == '`':
            value.append(substituted_value(text, i))
            i = substitution(text, i, items)
        elif text.startswith('${', i):
            end = text.find('}', i)
            end = len(text) if end < 0 else end
            value.append(text[i:end + 1])
            i = end + 1
        else:
            value.append(c)
            i += 1
    return ''.join(value), i


def parse(text):
    """Splits a shell text into Command objects and the subshell marks '(' and ')', in running order."""
    text = text.replace('\\\n', '')
    items, pending = [], []
    command = Command()
    word_end = -1

    def flush():
        nonlocal command
        if command.words or command.redirects or command.stdin:
            items.append(command)
        command = Command()

    i = 0
    while i < len(text):
        c, two = text[i], text[i:i + 2]
        if c in ' \t':
            i += 1
        elif c == '#':
            end = text.find('\n', i)
            i = len(text) if end < 0 else end
        elif c == '\n':
            flush()
            i = skip_heredocs(text, i + 1, pending)
        elif c in '<>' and text[i + 1:i + 2] == '(':
            end = closing_paren(text, i + 2)
            items.extend(parse(text[i + 2:end]))
            command.words.append(UNKNOWN)
            i = end + 1
        elif c in '<>' or two == '&>':
            operator = next(o for o in ('<<<', '<<-', '&>>', '<<', '<>', '<&', '&>', '>>', '>|', '>&', '<', '>')
                            if text.startswith(o, i))
            if word_end == i and command.words and command.words[-1].isdigit():
                command.words.pop()
            i += len(operator)
            while i < len(text) and text[i] in ' \t':
                i += 1
            target, i = read_word(text, i, items)
            if operator in ('<<', '<<-'):
                pending.append((command, target.replace(QUOTED_DOLLAR, '$'), operator == '<<-'))
                command.redirects.append((operator, target))
            elif operator == '<<<':
                command.stdin.append(target.replace(QUOTED_DOLLAR, '$'))
            else:
                command.redirects.append((operator, target))
        elif c in ';&|':
            flush()
            i += 2 if two in ('&&', '||', ';;', '|&') else 1
        elif two == '((' and opens_command(command.words):
            end = text.find('))', i + 2)
            end = len(text) if end < 0 else end
            substitutions(text[i + 2:end], items)
            i = end + 2
        elif c in '()':
            flush()
            items.append(c)
            i += 1
        else:
            word, i = read_word(text, i, items)
            word_end = i
            if word == '[[' and opens_command(command.words):
                end = text.find(']]', i)
                end = len(text) if end < 0 else end
                substitutions(text[i:end], items)
                i = end + 2
            command.words.append(word)
    flush()
    return items


def operands(args, value_flags=()):
    result, i, options = [], 0, True
    while i < len(args):
        arg = args[i]
        if options and arg == '--':
            options = False
        elif options and arg.startswith('-') and arg != '-':
            if arg in value_flags:
                i += 1
        else:
            result.append(arg)
        i += 1
    return result


def option_value(args, short, long):
    for i, arg in enumerate(args):
        if arg in (short, long):
            return args[i + 1] if i + 1 < len(args) else None
        if long and arg.startswith(long + '='):
            return arg.split('=', 1)[1]
    return None


def short_flags(args):
    return ''.join(a[1:] for a in args if a.startswith('-') and not a.startswith('--'))


def edited_files(args, code_letters):
    """File arguments of an in-place sed or perl call; empty when it does not edit in place."""
    in_place, has_code, files, i = False, False, [], 0
    while i < len(args):
        arg = args[i]
        if arg == '--':
            files += args[i + 1:]
            break
        if arg.startswith('--'):
            in_place = in_place or arg.startswith('--in-place')
            if arg.startswith(('--expression', '--file')):
                has_code = True
                i += 0 if '=' in arg else 1
        elif arg.startswith('-') and len(arg) > 1:
            for position, letter in enumerate(arg[1:], 1):
                if letter == 'i':
                    in_place = True
                    break
                if letter in code_letters:
                    has_code = True
                    i += 1 if position == len(arg) - 1 else 0
                    break
                if letter in 'IM':
                    break
        else:
            files.append(arg)
        i += 1
    return (files if has_code else files[1:]) if in_place else []


def curl_outputs(args):
    outputs, remote, directory, i = [], False, None, 0
    while i < len(args):
        arg = args[i]
        following = args[i + 1] if i + 1 < len(args) else None
        if arg in ('--output', '--dump-header', '--cookie-jar', '--trace', '--trace-ascii', '--stderr'):
            outputs.append(following)
            i += 1
        elif arg.startswith(('--output=', '--dump-header=', '--cookie-jar=')):
            outputs.append(arg.split('=', 1)[1])
        elif arg in ('--remote-name', '--remote-name-all'):
            remote = True
        elif arg == '--output-dir':
            directory = following
            i += 1
        elif arg.startswith('-') and not arg.startswith('--'):
            for position, letter in enumerate(arg[1:], 1):
                attached = arg[position + 1:]
                if letter == 'O':
                    remote = True
                elif letter in 'oDcHdXAebuFwmTxKECyYzrPQ':
                    if letter in 'oDc':
                        outputs.append(attached or following)
                    i += 0 if attached else 1
                    break
        i += 1
    outputs = [os.path.join(directory, o) if directory and o else o for o in outputs if o not in ('-', None)]
    return outputs + ([directory or '.'] if remote else [])


def wget_outputs(args):
    if '--spider' in args:
        return []
    target = option_value(args, '-P', '--directory-prefix') or '.'
    for i, arg in enumerate(args):
        clustered = re.fullmatch(r'-[A-Za-z]*O(.*)', arg)
        if arg.startswith('--output-document='):
            target = arg.split('=', 1)[1]
        elif arg == '--output-document' or clustered:
            attached = clustered.group(1) if clustered else ''
            target = attached or (args[i + 1] if i + 1 < len(args) else '.')
    return [] if target == '-' else [target]


def tar_outputs(args):
    letters = short_flags(args) + (args[0] if args and not args[0].startswith('-') else '')
    if 'x' in letters or '--extract' in args or '--get' in args:
        if 'O' in letters or '--to-stdout' in args:
            return []
        return [option_value(args, '-C', '--directory') or '.']
    if not (set(letters) & set('cru') or set(args) & {'--create', '--append', '--update'}):
        return []
    for i, arg in enumerate(args):
        cluster = arg.startswith('-') and not arg.startswith('--') or i == 0 and not arg.startswith('-')
        if cluster and 'f' in arg:
            attached = arg[arg.index('f') + 1:]
            archive = attached or (args[i + 1] if i + 1 < len(args) else '-')
            return [] if archive == '-' else [archive]
        if arg.startswith('--file='):
            return [arg.split('=', 1)[1]]
    return []


def call_arguments(code, start):
    depth, quote, arguments, current, i = 0, None, [], '', start
    while i < len(code):
        c = code[i]
        if quote:
            if c == '\\':
                current += code[i:i + 2]
                i += 2
                continue
            quote = None if c == quote else quote
        elif c in '"\'':
            quote = c
        elif c in '([{':
            depth += 1
        elif c in ')]}':
            if depth == 0:
                break
            depth -= 1
        elif c == ',' and depth == 0:
            arguments.append(current.strip())
            current = ''
            i += 1
            continue
        current += c
        i += 1
    return arguments + [current.strip()]


def opens_for_writing(code):
    for match in re.finditer(r'open\s*\(', code):
        before = code[max(0, match.start() - 8):match.start()]
        if before[-1:].isalnum() or before.endswith('_'):
            continue
        method = before.endswith('.') and not re.search(r'\b(io|codecs)\.\Z', before)
        arguments = call_arguments(code, match.end())
        position = 0 if method else 1
        mode = next((a[5:].strip() for a in arguments if re.match(r'mode\s*=', a)), None)
        if mode is None and len(arguments) > position and not re.match(r'\w+\s*=', arguments[position]):
            mode = arguments[position]
        if not mode:
            continue
        if re.fullmatch(r'[\'"][rbtU+]*[wax+][rwaxbtU+]*[\'"]', mode):
            return True
        if not method and mode[0] not in '"\'':
            return True
    return False


def awk_outputs(program):
    """Files an awk program redirects print output to; UNKNOWN for a computed target or a started command."""
    strings = []

    def keep(match):
        strings.append(match.group(1))
        return f'\x03{len(strings) - 1}\x03'

    code = re.sub(r'#.*', '', re.sub(r'"((?:\\.|[^"\\\n])*)"', keep, program))
    outputs = [UNKNOWN] if re.search(r'\bsystem\s*\(', code) else []
    count = 1
    while count:
        code, count = re.subn(r'\([^()]*\)', ' ', code)
    for statement in re.split(r'[;{}\n]', code):
        printed = re.search(r'\bprintf?\b(.*)', statement)
        redirect = printed and re.search(r'(>>?|(?<!\|)\|&?(?!\|))\s*(\S*)', printed.group(1))
        if not redirect:
            continue
        literal = re.fullmatch(r'\x03(\d+)\x03', redirect.group(2))
        to_file = redirect.group(1).startswith('>') and literal
        outputs.append(strings[int(literal.group(1))] if to_file else UNKNOWN)
    return outputs


class Analysis:
    def __init__(self, cwd):
        self.cwd = cwd
        self.home = os.environ.get('HOME', '/root')
        self.variables = {'HOME': self.home, 'PWD': cwd}
        self.stack = []
        self.writes = []
        self.denied = False
        self.runs_script = False
        self.raw_used = False
        self.raw_blocked = False
        self.depth = 0

    def expand(self, word):
        word = re.sub(r'\$\{([A-Za-z_]\w*)\}|\$([A-Za-z_]\w*)',
                      lambda m: self.variables.get(m.group(1) or m.group(2)) or UNKNOWN, word)
        word = re.sub(r'\$\{[^}]*\}|\$[$?!#@*0-9-]', UNKNOWN, word)
        return word.replace(QUOTED_DOLLAR, '$')

    def resolve(self, path, base=None):
        """Absolute form of a path, or None when it cannot be known."""
        base = self.cwd if base is None else base
        if path == '~' or path.startswith('~/'):
            path = self.home + path[1:]
        if not path.startswith('/'):
            if not base or path.startswith(UNKNOWN):
                return None
            path = base.rstrip('/') + '/' + path
        if UNKNOWN in path and '..' in path:
            return None
        return os.path.normpath(path)

    def zone(self, path):
        if path is None:
            return 'write'
        if any(path == d or path.startswith(d + '/') for d in MARKER_DIRS):
            return 'marker'
        if path == '/tmp' or path.startswith(('/tmp/', '/dev/')):
            return 'free'
        return 'write'

    def target(self, word, action, base=None):
        zone = self.zone(self.resolve(word, base))
        if zone == 'marker':
            self.denied = True
        elif zone == 'write':
            self.writes.append(f'{action} {word}'.replace(UNKNOWN, '…'))

    def is_project_script(self, word):
        if word.startswith(UNKNOWN + '/'):
            relative = word[2:]
        else:
            path = self.resolve(word)
            if path is None:
                relative = re.sub(r'^(\.{1,2}/)+', '', word)
            elif path.startswith(ROOT + '/'):
                relative = path[len(ROOT) + 1:]
            else:
                return False
        relative = re.sub(r'^\.claude/worktrees/[^/]+/', '', relative)
        return PROJECT_SCRIPT.fullmatch(relative) is not None

    def shell(self, text):
        if self.depth > 6:
            return
        self.depth += 1
        for item in parse(text):
            if item == '(':
                self.stack.append(self.cwd)
            elif item == ')':
                self.cwd = self.stack.pop() if self.stack else self.cwd
            else:
                for operator, word in item.redirects:
                    word = self.expand(word)
                    if '>' in operator and not (operator == '>&' and re.fullmatch(r'\d+-?|-', word)):
                        self.target(word, 'redirect to')
                self.run([self.expand(w) for w in item.words], item.stdin)
        self.depth -= 1

    def run(self, words, stdin):
        count = 0
        while count < len(words) and ASSIGNMENT.match(words[count]):
            count += 1
        if count == len(words) or words and words[0] in ('export', 'local', 'declare', 'readonly'):
            for word in words:
                if ASSIGNMENT.match(word):
                    name, value = word.split('=', 1)
                    self.variables[name.rstrip('+')] = value
            return
        words = self.without_prefixes(words[count:])
        if not words:
            return
        name, args = os.path.basename(words[0]), words[1:]
        if name in RAW_TOOLS:
            self.raw_used = True
            if name == 'docker':
                self.raw_blocked = self.raw_blocked or args[:1] in (['build'], ['run'])
            else:
                self.raw_blocked = self.raw_blocked or any(MAVEN_GOAL.search(a) for a in args)
        if self.is_project_script(words[0]):
            self.runs_script = True
        if name in ('cd', 'pushd'):
            where = operands(args)
            self.cwd = self.resolve(where[0] if where else self.home)
            self.variables['PWD'] = self.cwd
        elif name in ('bash', 'sh', 'zsh', 'dash'):
            self.run_shell(args, stdin)
        elif name in ('source', '.'):
            self.runs_script = self.runs_script or bool(args) and self.is_project_script(args[0])
        elif name == 'eval':
            self.shell(' '.join(args))
        elif re.fullmatch(r'python[\d.]*', name) or name in ('node', 'nodejs'):
            self.run_interpreter(name.startswith('python'), args, stdin)
        elif name == 'find':
            self.run_find(args)
        elif name == 'xargs':
            self.run_xargs(args)
        elif name == 'git':
            self.run_git(args)
        elif name == 'docker' and args[:1] == ['exec']:
            self.run_docker_exec(args[1:])
        else:
            for word, base in self.written_by(name, args):
                self.target(word, f'{name} to', base)

    def without_prefixes(self, words):
        while words and (os.path.basename(words[0]) in PREFIXES or words[0] == 'function'):
            if words[0] == 'function':
                words = words[2:]
                continue
            prefix, words = os.path.basename(words[0]), words[1:]
            while words and (words[0].startswith('-') or ASSIGNMENT.match(words[0])):
                flag, words = words[0], words[1:]
                if flag in PREFIX_VALUE_FLAGS.get(prefix, ()):
                    words = words[1:]
            if prefix == 'timeout':
                words = words[1:]
        return words

    def written_by(self, name, args):
        """(target, base directory) pairs a plain command writes."""
        targets = []
        if name in ('rm', 'rmdir', 'shred'):
            targets = operands(args, ('-n', '-s'))
        elif name == 'touch':
            targets = operands(args, ('-d', '-t', '-r'))
        elif name == 'mkdir':
            targets = operands(args, ('-m',))
        elif name == 'truncate':
            targets = operands(args, ('-s', '-r'))
        elif name in ('chmod', 'chown', 'chgrp'):
            targets = operands(args)[1:]
        elif name == 'tee':
            targets = operands(args)
        elif name in ('cp', 'mv', 'ln', 'install'):
            directory = option_value(args, '-t', '--target-directory')
            found = operands(args, ('-t', '-m', '-o', '-g', '-S'))
            if name == 'mv' or name == 'install' and '-d' in args:
                targets = found + ([directory] if directory else [])
            elif directory:
                targets = [directory]
            elif len(found) > 1:
                targets = found[-1:]
            elif name == 'ln' and found:
                targets = ['.']
        elif name == 'dd':
            targets = [a[3:] for a in args if a.startswith('of=')]
        elif name == 'sed':
            targets = edited_files(args, 'ef')
        elif name == 'perl':
            targets = edited_files(args, 'eE')
        elif name in ('awk', 'gawk') and option_value(args, '-i', '--include') == 'inplace':
            targets = operands(args, ('-i', '-f', '-v', '-F'))[1:]
        elif name in ('awk', 'gawk') and option_value(args, '-f', '--file') is None:
            program = operands(args, ('-i', '-v', '-F'))[:1]
            targets = awk_outputs(program[0]) if program else []
        elif name in ('sort', 'shuf'):
            targets = [v for v in [option_value(args, '-o', '--output')] if v]
        elif name == 'patch' and '--dry-run' not in args:
            targets = [option_value(args, '-o', '--output') or option_value(args, '-d', '--directory') or '.']
        elif name == 'curl':
            targets = curl_outputs(args)
        elif name == 'wget':
            targets = wget_outputs(args)
        elif name == 'tar':
            targets = tar_outputs(args)
        elif name == 'unzip' and not set(short_flags(args)) & set('lptZv'):
            targets = [option_value(args, '-d', None) or '.']
        elif name in ('gzip', 'gunzip', 'bzip2', 'bunzip2', 'xz', 'unxz'):
            if not set(short_flags(args)) & set('clt') and not set(args) & {'--stdout', '--test', '--list'}:
                targets = operands(args)
        elif name == 'rsync' and 'n' not in short_flags(args) and '--dry-run' not in args:
            found = operands(args, ('-e', '--exclude', '--rsh'))
            targets = found[-1:] if len(found) > 1 and ':' not in found[-1] else []
        elif name == 'docker' and args[:1] == ['cp']:
            found = operands(args[1:])
            targets = found[-1:] if len(found) > 1 and ':' not in found[-1] and found[-1] != '-' else []
        return [(t, None) for t in targets]

    def run_shell(self, args, stdin):
        i = 0
        while i < len(args) and args[i].startswith('-') and args[i] != '-':
            if re.fullmatch(r'-[A-Za-z]*c', args[i]):
                self.shell(args[i + 1] if i + 1 < len(args) else '')
                return
            i += 2 if args[i] in ('-o', '-O') else 1
        if i < len(args) and args[i] != '-':
            self.runs_script = self.runs_script or self.is_project_script(args[i])
            return
        for body in stdin:
            self.shell(body)

    def run_find(self, args):
        roots, i = [], 0
        while i < len(args) and args[i] not in ('(', '!') and (not args[i].startswith('-') or args[i] in ('-H', '-L', '-P')):
            if not args[i].startswith('-'):
                roots.append(args[i])
            i += 1
        roots = roots or ['.']
        for position in range(i, len(args)):
            arg = args[position]
            if arg == '-delete':
                for root in roots:
                    self.target(root, 'find -delete in')
            elif arg in ('-exec', '-execdir', '-ok', '-okdir'):
                inner = []
                for word in args[position + 1:]:
                    if word in (';', '+'):
                        break
                    inner.append(word)
                for root in roots:
                    self.run([root if w == '{}' else w for w in inner], [])
            elif arg in ('-fprint', '-fprintf', '-fls', '-fprint0') and position + 1 < len(args):
                self.target(args[position + 1], 'find to')

    def run_xargs(self, args):
        i, placeholder = 0, None
        while i < len(args) and args[i].startswith('-'):
            arg = args[i]
            if arg == '-I':
                placeholder = args[i + 1] if i + 1 < len(args) else None
                i += 1
            elif arg.startswith('-I'):
                placeholder = arg[2:]
            elif arg in ('-n', '-P', '-L', '-a', '-d', '-E', '-s'):
                i += 1
            i += 1
        inner = args[i:]
        if inner:
            inner = [w.replace(placeholder, UNKNOWN) for w in inner] if placeholder else inner + [UNKNOWN]
            self.run(inner, [])

    def run_docker_exec(self, args):
        """Reads the command run in a container for raw tools and project scripts, not for writes."""
        i = 0
        while i < len(args) and args[i].startswith('-'):
            i += 2 if args[i] in DOCKER_EXEC_VALUE_FLAGS else 1
        inner = Analysis(self.cwd)
        inner.depth = self.depth
        inner.run(args[i + 1:], [])
        self.raw_used = self.raw_used or inner.raw_used
        self.raw_blocked = self.raw_blocked or inner.raw_blocked
        self.runs_script = self.runs_script or inner.runs_script

    def run_git(self, args):
        i, where = 0, self.cwd
        while i < len(args) and args[i].startswith('-'):
            if args[i] == '-C' and i + 1 < len(args):
                where = self.resolve(args[i + 1], where)
                i += 1
            elif args[i] == '-c':
                i += 1
            elif args[i].startswith('--work-tree='):
                where = self.resolve(args[i].split('=', 1)[1], where)
            i += 1
        subcommand, rest = (args[i], args[i + 1:]) if i < len(args) else ('', [])
        if subcommand in ('diff', 'log', 'show', 'format-patch'):
            output = option_value(rest, None, '--output')
            if output:
                self.target(output, f'git {subcommand} to', where)
            return
        changes_branch = subcommand == 'branch' and (set(short_flags(rest)) & set('dDmM')
                                                     or set(rest) & {'--delete', '--move'})
        changes_worktree = subcommand == 'worktree' and rest[:1] in (['add'], ['move'], ['remove'])
        if subcommand not in GIT_WRITES and not changes_branch and not changes_worktree:
            return
        if subcommand == 'stash' and rest[:1] in (['list'], ['show']):
            return
        if subcommand == 'apply' and set(rest) & {'--check', '--stat', '--numstat', '--summary'} and '--apply' not in rest:
            return
        if subcommand == 'clean' and any(a == '--dry-run' or re.fullmatch(r'-[A-Za-z]*n[A-Za-z]*', a) for a in rest):
            return
        zone = self.zone(where)
        if zone == 'marker':
            self.denied = True
        elif zone == 'write':
            self.writes.append(f'git {subcommand}')

    def run_interpreter(self, python, args, stdin):
        code, rest, i = None, [], 0
        inline = ('-c',) if python else ('-e', '-p', '-pe', '--eval', '--print')
        while i < len(args):
            arg = args[i]
            if arg in inline or python and re.fullmatch(r'-[A-Za-z]*c', arg):
                code, rest = (args[i + 1] if i + 1 < len(args) else ''), args[i + 2:]
                break
            if arg == '-':
                rest = args[i + 1:]
                break
            if python and arg == '-m':
                return
            if not arg.startswith('-'):
                return
            i += 2 if arg in ('-W', '-X') else 1
        self.code(code if code is not None else '\n'.join(stdin), python, rest)

    def code(self, code, python, rest):
        if python:
            for match in re.finditer(r'os\.system\(\s*[rf]?(["\'])(.*?)\1', code):
                self.shell(match.group(2))
            writes = any(p.search(code) for p in PYTHON_WRITES) or opens_for_writing(code)
        else:
            writes = NODE_WRITES.search(code) is not None
        if not writes:
            return
        literals = [m.group(2) if m.group(1) else m.group(4) for m in STRING_LITERAL.finditer(code)]
        paths = [s for s in literals if PATH_LIKE.fullmatch(s)]
        if 'sys.argv' in code or 'process.argv' in code:
            paths += [a for a in rest if not a.startswith('-')]
        zones = {self.zone(self.resolve(p)): p for p in paths}
        if 'marker' in zones:
            self.denied = True
        elif not paths or 'write' in zones:
            self.writes.append('inline code writes ' + zones.get('write', 'a computed path'))


def decide(event):
    """The decision as (kind, reason) or None, and whether the command uses Maven or docker directly."""
    analysis = Analysis(event.get('cwd') or ROOT)
    analysis.shell(event['tool_input']['command'])
    session = event.get('session_id', '')
    known = re.fullmatch(r'[A-Za-z0-9_-]+', session) is not None
    approved = known and os.path.exists(f'{MARKERS}/{session}')
    read = known and all(os.path.exists(f'{READ_MARKERS}/{session}/{name}') for name in REQUIRED_READS)
    return verdict(analysis, approved, read), analysis.raw_used


def verdict(analysis, approved, read):
    if analysis.denied:
        return 'deny', 'Only the reply of the owner opens the approval gate: no command writes into a marker folder.'
    if analysis.raw_blocked:
        return 'deny', BLOCKED_RAW
    if analysis.runs_script and not read:
        return 'deny', UNREAD_RULES
    if analysis.runs_script:
        if approved:
            return 'allow', 'Approval Rule: already approved -- holds until the next new (non-approval) user message.'
        return 'ask', 'Approval Rule: project script invocation needs explicit confirmation (plan + approval).'
    if analysis.writes and not approved:
        return 'ask', f'Approval Rule: this command writes without an approval ({analysis.writes[0][:200]}).'
    return None


def main():
    decision, raw_used = decide(json.load(sys.stdin))
    output = {'hookEventName': 'PreToolUse'}
    if decision:
        output.update(permissionDecision=decision[0], permissionDecisionReason=decision[1])
    if raw_used:
        output['additionalContext'] = RAW_CONTEXT
    if decision or raw_used:
        print(json.dumps({'hookSpecificOutput': output, **({'systemMessage': RAW_NOTE} if raw_used else {})}))


if __name__ == '__main__':
    main()
