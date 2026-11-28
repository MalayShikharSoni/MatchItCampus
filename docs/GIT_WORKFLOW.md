# Git workflow

How the two of us (Dev A and Dev B) build MatchIt Campus with Git and GitHub, followed by a
hands-on exercise in branching, pull requests and conflict resolution that we do ourselves.

Repository: `https://github.com/MalayShikharSoni/MatchItCampus.git`. Dev A owns it, and Dev B
is a collaborator with write access.

## 1. How we work

We build one **phase** at a time and **alternate laptops**. Each phase has a driver, the person
whose laptop it runs on. Only one of us works at a time, so we commit directly to `main`.

Phase 1 was done the "textbook" way, on a feature branch merged through pull request #1. From
Phase 2 on we switched to working on `main` only (recorded in `docs/HANDOFF.md`, section 3).
With strictly one person working at a time, a branch and a PR per phase added steps without
protecting anything. The conflict exercise below keeps the branch + PR practice for the course.

### Starting a session

```bash
git checkout main      # switch to the main branch
git pull               # download and merge everything the other person pushed
git config user.name   # check whose laptop this is (the commits will carry this name)
git config user.email
```

- `git checkout main` switches the working folder to the `main` branch.
- `git pull` is `git fetch` (download new commits from GitHub) followed by `git merge` (bring
  them into my local `main`). Because we never work at the same time, this is always a
  fast-forward: my `main` just moves ahead to match GitHub's, and no merge commit is created.

Then read `docs/HANDOFF.md`. It is the only record of what the previous session did, which
decisions were made, and what's still to do.

### During a session

```bash
git status                          # what changed, what's staged
git diff                            # the exact line changes not yet staged
git add app/src/.../File.kt         # stage specific files by path
git commit -m "feat: add the claim sheet"
git log --oneline -10               # the last 10 commits, one line each
```

- `git status` lists modified, staged and untracked files. Check it before every commit, so
  nothing that shouldn't be shared (for example `app/google-services.json` or
  `MATCHIT_CAMPUS_PROMPT.md`, both git-ignored) is staged by mistake.
- `git add <path>` stages a file: it goes into the next commit. We add files **by path**
  rather than `git add -A`, for the same reason.
- `git commit -m` records the staged changes with a message. We use **conventional commits**:
  `feat:` (new feature), `fix:`, `test:`, `docs:`, `refactor:`, `build:`, `chore:`. We keep
  commits small and focused, several per phase, so the history explains itself and any one
  change can be reverted on its own.

### Ending a session

```bash
git log origin/main..HEAD --format='%an <%ae> | %cn <%ce>%n%B'   # review what will be pushed
git ls-files MATCHIT_CAMPUS_PROMPT.md .claude                      # must print nothing
git push origin main                                               # upload to GitHub
```

- `origin/main..HEAD` means "commits I have that GitHub doesn't have yet". The format prints
  each commit's author, committer and full message, so we can check that every commit is credited
  only to Dev A or Dev B, with no tool bylines.
- `git ls-files <path>` prints a path only if Git tracks it. The brief and the local tool
  settings must never be tracked.
- `git push origin main` sends my new commits to the `main` branch on GitHub (`origin` is the
  name of the remote we cloned from; `git remote -v` shows its URL).

Before pushing, update `docs/HANDOFF.md` so the next session, possibly on the other laptop,
knows where things stand.

### Rules we keep

- Each laptop commits with its own git identity. We never pass `--author` or change someone
  else's config.
- We never rewrite history that's already pushed: no `git push --force`, no amending pushed
  commits.
- Secrets and machine-specific files stay out of Git (`.gitignore`): `local.properties`,
  `app/google-services.json`, `.idea/`, `.claude/`, `build/`.

## 2. Exercise: a merge conflict, resolved by hand

**Do this yourselves, on your own laptops.** It's practice for the viva, so no tool should do it
for you. It takes about 20 minutes. You'll each create a branch, change **the same line** of the
same file, open pull requests, merge one, and resolve the conflict in the other.

### Step 0: Dev A prepares a practice file on `main`

```bash
git checkout main
git pull
```

Create `docs/CONFLICT_PRACTICE.md` with this content:

```
# Conflict practice

Team motto: Find it, match it, return it.
```

```bash
git add docs/CONFLICT_PRACTICE.md
git commit -m "docs: add a file for the conflict exercise"
git push origin main
```

### Step 1: each of us makes a branch from the same `main`

**Dev A:**

```bash
git checkout main
git pull
git checkout -b practice/dev-a-motto
```

**Dev B:**

```bash
git checkout main
git pull
git checkout -b practice/dev-b-motto
```

- `git checkout -b <name>` creates a new branch starting at the current commit and switches to
  it. Both branches start from the **same** commit (the one from step 0). That shared starting
  point is the **merge base** Git will compare against later.

### Step 2: both edit the same line

**Dev A** changes the motto line to:

```
Team motto: Lost on campus? MatchIt finds it.
```

**Dev B** changes the same line to:

```
Team motto: Every lost thing has a finder.
```

Each of us then commits and pushes our own branch:

```bash
git add docs/CONFLICT_PRACTICE.md
git commit -m "docs: propose a new team motto"
git push -u origin practice/dev-a-motto      # Dev B: practice/dev-b-motto
```

- `git push -u origin <branch>` creates the branch on GitHub and sets it as the branch's
  **upstream**, so a later plain `git push` or `git pull` on this branch knows where to go.

### Step 3: open both pull requests; Dev A's merges first

1. On GitHub, each of us opens a **pull request** from our branch into `main` (GitHub offers a
   "Compare & pull request" button right after the push).
2. Dev B reviews Dev A's PR: read the diff in **Files changed**, leave a comment, **Approve**.
3. Dev A merges it with **Merge pull request** (a merge commit), then deletes the branch with
   the button GitHub shows.
4. Now look at Dev B's PR: GitHub says **"This branch has conflicts that must be resolved"**.
   Both branches changed the same line since the merge base, and Git can't know which version
   we want.

### Step 4: Dev B brings `main` into the branch and resolves the conflict

```bash
git checkout practice/dev-b-motto   # make sure I'm on my branch
git fetch origin                    # download Dev A's merge, but don't change my files yet
git merge origin/main               # merge the updated main into my branch
```

- `git fetch origin` updates `origin/main` (my local copy of what GitHub's `main` looks like)
  without touching my branch.
- `git merge origin/main` tries to combine `main`'s changes into my branch. Git prints:

```
Auto-merging docs/CONFLICT_PRACTICE.md
CONFLICT (content): Merge conflict in docs/CONFLICT_PRACTICE.md
Automatic merge failed; fix conflicts and then commit the result.
```

`git status` now lists the file under **"Unmerged paths"**. The file contains **conflict
markers**:

```
<<<<<<< HEAD
Team motto: Every lost thing has a finder.
=======
Team motto: Lost on campus? MatchIt finds it.
>>>>>>> origin/main
```

- Between `<<<<<<< HEAD` and `=======` is **my** version (the branch I'm on).
- Between `=======` and `>>>>>>> origin/main` is the **incoming** version (Dev A's, from `main`).

**Resolve it in Android Studio:**

1. **Git → Resolve Conflicts…** (or the "Resolve" link in the notification). The file is listed.
   Double-click it.
2. The merge tool shows three panes: **left** = your changes (`HEAD`), **right** = theirs
   (`origin/main`), **middle** = the result that will be saved.
3. Use the arrows (`>>` / `<<`) to take one side, or both, or type directly in the middle
   pane. For example, agree on a combined motto:
   `Team motto: Lost on campus? Every lost thing has a finder.`
4. Click **Apply**. Android Studio removes the markers and marks the file as resolved.

(Resolving by hand in any editor works too: delete the marker lines, keep the text you want,
save, then `git add docs/CONFLICT_PRACTICE.md`.)

Finish the merge:

```bash
git status                  # the file should now be under "Changes to be committed"
git commit                  # completes the merge; Git pre-fills "Merge remote-tracking branch 'origin/main' ..."
git log --oneline --graph -5
git push                    # updates the PR branch on GitHub
```

- `git commit` with no `-m` during a merge opens an editor with the merge message already
  written. Save and close it. (In Android Studio, the commit dialog does the same.)
- `git log --graph` draws the history: you'll see two lines of development joining at the merge
  commit.
- `git push` works without arguments because of the `-u` in step 2.

### Step 5: review and merge Dev B's PR

1. On GitHub, Dev B's PR now says **"This branch has no conflicts with the base branch"**.
2. Dev A reviews it. **Files changed** shows only the resolved line, compared with the new
   `main`. Approve it, merge it, and delete the branch.
3. Both of us update our local `main` and tidy up:

```bash
git checkout main
git pull
git branch -d practice/dev-a-motto     # Dev B: practice/dev-b-motto
git fetch --prune                      # forget remote branches that were deleted on GitHub
```

- `git branch -d` deletes a local branch, but only if it's already merged (it refuses
  otherwise, which is a useful safety check). `-D` would force it.
- `git fetch --prune` removes stale `origin/practice/...` references.

Optionally delete `docs/CONFLICT_PRACTICE.md` afterwards with one more small commit on `main`.

### What to be able to explain afterwards

- **Why did the conflict happen?** Both branches changed the same line after their common
  ancestor (the merge base). Changes to different lines, or different files, merge
  automatically.
- **Merge vs rebase:** we merged `main` into the branch. That keeps the history as it happened
  and is safe for a branch that's already pushed. A rebase would replay Dev B's commit on top of
  the new `main` (a straight-line history), but it rewrites commits, which means a force-push of
  a shared branch.
- **What does a pull request add over pushing to `main`?** A place to review the diff before it
  lands, to discuss it, and to see that it merges cleanly, plus a record of who approved what.
- **How do we avoid conflicts in normal work?** One person works at a time, every session starts
  with `git pull`, commits are small, and IDE files (`.idea/`) are git-ignored so they never
  clash.
