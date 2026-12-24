require 'yaml'
require_relative 'checkout_credentials'

workflow_path = ARGV.fetch(0, File.expand_path('../workflows/docs.yml', __dir__))
workflow = YAML.safe_load_file(workflow_path)
jobs = workflow.fetch('jobs')
build = jobs.fetch('build')
deploy = jobs.fetch('deploy')
build_permissions = build.fetch('permissions', workflow['permissions'])
deploy_permissions = deploy['permissions']

check_checkout_credentials(build.fetch('steps'))

unless build_permissions == { 'contents' => 'read' }
  abort 'The docs build must have only contents: read.'
end

unless deploy_permissions == { 'pages' => 'write', 'id-token' => 'write' }
  abort 'The deploy job must have only pages: write and id-token: write.'
end

events = workflow.fetch('on') { workflow.fetch(true) }
unless events.key?('pull_request') && events['pull_request'].nil?
  abort 'The Docs workflow must run on all pull requests.'
end

dokka = build.fetch('steps').find { |step| step['run'] == './gradlew dokkaGeneratePublicationHtml' }
unless dokka && !dokka.key?('if') && !build.key?('if')
  abort 'The docs build must run Dokka on pull requests.'
end

lint = build.fetch('steps').find { |step| step['run'] == 'npm run docs:lint' }
unless lint && !lint.key?('if') && !lint['continue-on-error']
  abort 'The docs build must enforce lint on pull requests.'
end

unless deploy['if'] == "github.event_name != 'pull_request'"
  abort 'The docs deploy job must exclude pull requests.'
end

action_refs = jobs.values.flat_map do |job|
  [job['uses'], *job.fetch('steps', []).filter_map { |step| step['uses'] }].compact
end
unpinned_refs = action_refs.reject { |ref| ref.start_with?('./') || ref.match?(/@[0-9a-f]{40}\z/) }
abort "External Docs actions must use full commit SHAs: #{unpinned_refs.join(', ')}" unless unpinned_refs.empty?
