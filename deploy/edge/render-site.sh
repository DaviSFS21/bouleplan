#!/usr/bin/env bash
# Usage: render-site.sh <staging|production> <host> <edge alias>
# Prints the Caddy site block of one environment.
set -euo pipefail

env=${1:?usage: render-site.sh <staging|production> <host> <edge alias>}
host=${2:?missing host}
alias=${3:?missing edge alias}

[[ $env == staging || $env == production ]] || { echo "unknown environment: $env" >&2; exit 1; }
[[ $host =~ ^[a-z0-9]([a-z0-9.-]*[a-z0-9])?$ ]] || { echo "invalid host: $host" >&2; exit 1; }
[[ $alias =~ ^[a-z0-9][a-z0-9-]*$ ]] || { echo "invalid alias: $alias" >&2; exit 1; }

robots=""
if [[ $env == staging ]]; then
  robots=$'\n\t\tX-Robots-Tag "noindex, nofollow"'
fi

cat <<SITE
$host {
	log {
		output stdout
		# The one-time sign-in token travels in the query of /entrar/confirmar, and the page's own
		# requests carry that URL as Referer.
		format filter {
			wrap json
			fields {
				request>uri query {
					delete token
				}
				request>headers>Referer delete
			}
		}
	}
	encode zstd gzip
	header {
		Strict-Transport-Security "max-age=31536000; includeSubDomains"
		-Server$robots
	}
	reverse_proxy $alias:3000 {
		# Overwrites any client-supplied value; the API trusts this header from the web container.
		header_up X-Forwarded-For {remote_host}
	}
}
SITE
