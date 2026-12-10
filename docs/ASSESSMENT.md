# Assessment rehearsal

Use a working local cluster and a clean Git working tree. The assessment asks
you to predict the result, make the change, show evidence, explain it, and put
it back. Practise ahead of time; do not assume reconciliation finishes within a
particular number of seconds. Check the current state before the freeze.

## Show the chain

1. Show the frozen `main` commit and its successful push run in GitHub Actions.
   In that run, open the test job and the successful image push; open the GHCR
   package and find the full commit SHA tag.
2. Show `argocd/application.yaml`, then `kubectl -n argocd get application
   java-notes-api -o wide`. Check its revision is the Git revision you expect.
3. Show the image tag in `k8s/deployment.yaml` and the running image with
   `kubectl -n default get deployment java-notes-api -o jsonpath='{.spec.template.spec.containers[0].image}'`.
   The image tag identifies the image's source commit; it can be older than the
   later Git commit that updated the Deployment to reference that image.
4. Show `kubectl -n default get pods -l app=java-notes-api` and the dashboard
   below. Generate some requests so the request rate is visible.

## Dashboard for the Kubernetes app

This local Docker Desktop setup scrapes the Kubernetes Service through a
port-forward; it does not scrape every replica independently. Run from the repo
root. Keep the first command running in its own terminal:

```bash
kubectl -n default port-forward service/java-notes-api 18080:80
```

In another terminal:

```bash
curl -fsS http://localhost:18080/healthz
docker compose -f monitoring/compose.yaml -f monitoring/compose.k8s.yaml \
  up -d --no-deps prometheus grafana
curl -fsS http://localhost:18080/ >/dev/null
```

Open Prometheus at http://localhost:9090/targets and verify the `app` target is
UP, then open Grafana at http://localhost:3000 and the **Java Notes API - RED**
dashboard. Prometheus scrapes every five seconds; request-rate graphs need
multiple scrapes and traffic. This Compose configuration is for local Docker
Desktop: `host.docker.internal` connects back to the host. The port-forward
selects a pod and can exit when that pod terminates. If it exits during an
exercise, restart it after the Service and a ready pod return. An `up` value of
0 means the scrape path failed, which can include a stopped port-forward; use
pods and Service status to distinguish the cause. The dashboard does not prove
that every replica is healthy.

To stop only these monitoring containers afterwards:

```bash
docker compose -f monitoring/compose.yaml -f monitoring/compose.k8s.yaml stop prometheus grafana
```

## Live changes

For a Git-driven exercise, edit on a branch, open a pull request, wait for its
checks, and merge to `main` when ready. Observe Argo CD and Kubernetes. Restore
the original state with `git revert <change-commit>` on a branch and merge the
revert. Reverting a GitHub merge commit may require `git revert -m 1 <merge-sha>`;
inspect the history first. Do not use a destructive reset to undo published
history. If a deliberately broken manifest prevents a PR check from passing,
coordinate the exercise with your assessment workflow.

1. **Readiness:** change only `readinessProbe.httpGet.path` in
   `k8s/deployment.yaml` to a nonexistent path. Watch
   `kubectl -n default get pods -w` and `kubectl -n default describe pod <new-pod>`.
   New pods fail readiness; a rolling update may keep old ready pods serving.
   Revert and wait for a healthy rollout.
2. **Replicas:** change `spec.replicas` from 2 to 3 in Git and show three ready
   pods. Then run `kubectl -n default scale deployment/java-notes-api --replicas=1`
   and watch Argo CD's self-healing restore the Git value. Revert the Git change
   and wait for two ready pods.
3. **Rollback:** identify the commit that changed the image tag, revert it
   through Git, then show the older tag, rollout and healthy pods. Restore the
   intended version with a further Git commit; verify both versions exist.
4. **ConfigMap:** change `GREETING` in `k8s/configmap.yaml`, and also change a
   harmless pod-template annotation such as `assessment.example/config-version`
   in `k8s/deployment.yaml` to trigger a rollout. The app reads environment
   variables at startup. Show the changed text with
   `curl -fsS http://localhost:18080/` after restarting the port-forward if needed.
   Revert both changes and confirm the original response.
5. **Service self-heal:** keep a second terminal running
   `kubectl -n default get service java-notes-api -w`. Delete the Service with
   `kubectl -n default delete service java-notes-api` and time its return. Argo CD
   is configured for self-heal, but the actual delay must be measured; a return
   within one minute is not guaranteed. Restart the port-forward if it exited.
6. **Fail a test:** add an intentional failure on a short-lived PR branch. Show
   the failed test and explain that `publish` has `needs: tests`; it is also
   restricted to pushes, so PRs never publish even when tests pass. Revert the
   failure. If demonstrating the dependency on a push is required, agree a safe
   workflow with the examiner instead of breaking the frozen `main` branch.
7. **Stop the app:** change replicas to 0 through Git and watch the Prometheus
   `up{job="app"}` query. Note the time when the last pod stops and the time the
   scrape turns 0; the five-second scrape interval is not an end-to-end timing
   guarantee. A terminated port-forward also makes the target fail. Revert,
   wait for ready pods, restart the port-forward and check that `up` returns to 1.
8. **Terraform plan:** in `infra/`, change the `restart_policy` default from
   `no` to `unless-stopped`, then run `terraform init` and `terraform plan`.
   Explain whether the existing container changes or resources are created;
   the result depends on local state. Do not apply the plan. Revert the edit.

## Explain a failed Actions run

[This red run](https://github.com/bqtznv/java-notes-api/actions/runs/38070190210)
failed in `Run tests`: the workflow invoked `./scripts/test-missing.sh`, which did
not exist, and the shell returned exit code 127. Show the log and explain how
the workflow now calls `./scripts/test.sh`.
