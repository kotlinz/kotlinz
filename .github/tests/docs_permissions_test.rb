require 'yaml'

workflow_path = ARGV.fetch(0, File.expand_path('../workflows/docs.yml', __dir__))
workflow = YAML.safe_load_file(workflow_path)
jobs = workflow.fetch('jobs')
build = jobs.fetch('build')
deploy = jobs.fetch('deploy')
build_permissions = build.fetch('permissions', workflow['permissions'])
deploy_permissions = deploy['permissions']

unless build_permissions == { 'contents' => 'read' }
  abort 'The docs build must have only contents: read.'
end

unless deploy_permissions == { 'pages' => 'write', 'id-token' => 'write' }
  abort 'The deploy job must have only pages: write and id-token: write.'
end

events = workflow.fetch('on') { workflow.fetch(true) }
paths = events.fetch('pull_request').fetch('paths')
dokka_paths = %w[
  Module.md src/main/kotlin/** build.gradle.kts settings.gradle.kts gradle.properties
  gradle/wrapper/** gradlew lens-processor/build.gradle.kts lens-processor-test/build.gradle.kts
]
missing_paths = dokka_paths - paths
abort "Missing Dokka pull request paths: #{missing_paths.join(', ')}" unless missing_paths.empty?

dokka = build.fetch('steps').find { |step| step['run'] == './gradlew dokkaGeneratePublicationHtml' }
unless dokka && !dokka.key?('if') && !build.key?('if')
  abort 'The docs build must run Dokka on pull requests.'
end

unless deploy['if'] == "github.event_name != 'pull_request'"
  abort 'The docs deploy job must exclude pull requests.'
end

action_refs = jobs.values.flat_map do |job|
  [job['uses'], *job.fetch('steps', []).filter_map { |step| step['uses'] }].compact
end
unpinned_refs = action_refs.reject { |ref| ref.start_with?('./') || ref.match?(/@[0-9a-f]{40}\z/) }
abort "External Docs actions must use full commit SHAs: #{unpinned_refs.join(', ')}" unless unpinned_refs.empty?
