require 'yaml'

workflow_path = ARGV.fetch(0, File.expand_path('../workflows/ci.yml', __dir__))
workflow = YAML.safe_load_file(workflow_path)
action_refs = workflow.fetch('jobs').values.flat_map do |job|
  [job['uses'], *job.fetch('steps', []).filter_map { |step| step['uses'] }].compact
end

unpinned_refs = action_refs.reject { |ref| ref.start_with?('./') || ref.match?(/@[0-9a-f]{40}\z/) }
abort "External CI actions must use full commit SHAs: #{unpinned_refs.join(', ')}" unless unpinned_refs.empty?
