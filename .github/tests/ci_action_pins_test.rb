require 'yaml'
require_relative 'checkout_credentials'

workflow_paths = ARGV.empty? ? Dir[File.expand_path('../workflows/*.{yml,yaml}', __dir__)] : ARGV
abort 'No workflows found.' if workflow_paths.empty?

unpinned_refs = workflow_paths.flat_map do |path|
  workflow = YAML.safe_load_file(path)
  action_refs = workflow.fetch('jobs').values.flat_map do |job|
    steps = job.fetch('steps', [])
    check_checkout_credentials(steps)
    [job['uses'], *steps.filter_map { |step| step['uses'] }].compact
  end

  action_refs.filter_map do |ref|
    "#{File.basename(path)}: #{ref}" unless ref.start_with?('./') || ref.match?(/@[0-9a-f]{40}\z/)
  end
end

abort "External workflow actions must use full commit SHAs: #{unpinned_refs.join(', ')}" unless unpinned_refs.empty?
