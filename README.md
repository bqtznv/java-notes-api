# Java Notes API

A small HTTP service written in Java for the INF 345 M1 project.

## Requirements

- JDK 11 or newer
- Maven 3.9 or newer (dependencies are pinned in `pom.xml`)

## Run

```bash
./scripts/run.sh
```

The service uses the `PORT` environment variable. It defaults to port `8080`.

For example:

```bash
PORT=4567 ./scripts/run.sh
```

## Test

```bash
./scripts/test.sh
```

## Endpoints

- `GET /` returns service information
- `GET /healthz` returns `200` and `ok`
- `GET /notes` returns the number of notes
- `GET /metrics` returns Prometheus metrics

## What it does

Java Notes API is a small HTTP service. `GET /` returns service information, `GET /healthz` returns `200` and `ok`, and `GET /notes` returns the number of notes.

## Rollback

To roll back a deployment, run `git revert <commit>` for the commit that changed the
deployed image, then push the revert commit to `main`. Argo CD automatically syncs the
repository and restores the previous pinned image version.

## Infrastructure as code (M6, Week 11)

`infra/` runs the published, SHA-pinned Java Notes API image with Terraform
(1.10 or newer), the Docker provider, a Docker network and a container.
The Docker provider constraint `~> 4.6` accepts 4.6 and newer 4.x releases,
but excludes 5.0. The committed `.terraform.lock.hcl` records the exact
provider version and verified checksums; state and provider caches are ignored
because they contain machine-specific IDs and potentially sensitive values.

```bash
cd infra
# macOS Docker Desktop only:
export DOCKER_HOST="$(docker context inspect --format '{{.Endpoints.docker.Host}}')"
terraform init
terraform fmt -check -recursive
terraform validate
terraform plan
terraform apply
curl "$(terraform output -raw healthz_url)"
```

The initial plan creates three resources. `docker_image.app.image_id` and
`docker_network.app.name` make Terraform create the image and network before
the container. The image and container explicitly use `linux/amd64`, following
the lab scaffold, so Docker Desktop can emulate Intel on an Apple silicon Mac.

Changing the restart policy updates the existing container. Changing its
published port replaces the container. Test these with plans before applying:

```bash
terraform plan -var restart_policy=unless-stopped
terraform plan -var host_port=9090
```

Terraform detects drift when it refreshes during a plan; it is not a continuous
controller like Argo CD. After manually removing the Terraform-owned container,
the next plan proposes recreating it. Clean up the exercise with
`terraform destroy`; `keep_locally = true` preserves the downloaded image.

The **Terraform** GitHub Actions workflow checks format, validation and plan.
A manual run also applies on the runner, calls `/healthz`, and destroys the
resources. All state stays on that disposable runner.

## Ansible practice (Week 11)

```bash
ansible-playbook -i ansible/inventory.ini ansible/site.yml --syntax-check
ansible-playbook -i ansible/inventory.ini ansible/site.yml
ansible-playbook -i ansible/inventory.ini ansible/site.yml
ansible-playbook -i ansible/inventory.ini ansible/site.yml --check --diff -e app_port=9090
```

The playbook creates `~/inf345-app/app.env`. Its handler records a simulated
restart only when the configuration changes. The second normal run must have
`changed=0`; check mode previews a port change without editing the file.
The **Ansible** workflow verifies the syntax and runs the playbook twice,
failing if the second run changes anything or matches no hosts.

## Observability (M6, Week 12)

The service uses the Prometheus Java client from `pom.xml`; Maven includes it in
the Docker image. `http_requests_total` counts real requests with `method`,
`route` and `code` labels. `http_request_duration_seconds` records their duration
in histogram buckets with `method` and `route` labels. Unknown URLs share the
`unmatched` route, so random paths cannot create unlimited time series. Each
request writes one JSON log record with the bounded route and no credentials.

A histogram preserves a latency distribution and supports p95 across replicas;
an average alone hides slow requests. Request counts become requests per second
with `rate()`. Kubernetes scrape annotations live on `spec.template.metadata`
because Prometheus discovers Pods, and the template supplies their annotations.

```bash
docker compose -f monitoring/compose.yaml up -d --build
curl http://localhost:8080/healthz
curl http://localhost:8080/metrics
```

Open Prometheus at `http://localhost:9090` and Grafana at `http://localhost:3000`.
The stack binds to loopback and permits anonymous Grafana access for local lab
use. Prometheus scrapes `app:8080/metrics` every five seconds. Grafana loads the
Prometheus data source and `dashboards/notes.json` automatically. The dashboard
shows request rate by route, 5xx error share, p95 latency and `up{job="app"}`.
Generate requests to `/healthz` and an unknown path to populate the panels.

Recreate Grafana to verify provisioning persists from Git:

```bash
docker compose -f monitoring/compose.yaml up -d --force-recreate grafana
docker compose -f monitoring/compose.yaml down
```

The **M6** pull-request workflow builds the image, runs the official grader with
no internet available to the application, uses checksum-verified Prometheus and
promtool 3.13.3, and runs the Terraform checks. It also verifies the provisioned
monitoring stack. The marker and Week 11 checker are downloaded to the runner's
temporary directory and are never committed to this repository.
