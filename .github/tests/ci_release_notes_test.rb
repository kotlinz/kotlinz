require 'open3'
require 'tmpdir'
require 'yaml'

workflow = YAML.safe_load_file(File.expand_path('../workflows/ci.yml', __dir__))
steps = workflow.fetch('jobs').fetch('build').fetch('steps')
notes_step = steps.find { |step| step['name'] == 'Generate release notes' }
abort 'Release notes must run only for tags.' unless notes_step&.fetch('if') == "github.ref_type == 'tag'"

root = File.expand_path('../..', __dir__)
Dir.mktmpdir('release-notes-', root) do |directory|
  summary_path = File.join(directory, 'summary.md')
  summaries = %w[0.1.0 0.3.0].to_h do |tag|
    File.write(summary_path, '')
    env = { 'RELEASE_TAG' => tag, 'GITHUB_STEP_SUMMARY' => summary_path }
    output, status = Open3.capture2e(env, 'bash', '-e', '-c', notes_step.fetch('run'), chdir: root)
    abort "Release notes failed for #{tag}.\n#{output}" unless status.success?

    [tag, File.read(summary_path)]
  end

  first = summaries.fetch('0.1.0')
  unless first.start_with?("## Release notes for 0.1.0\n") &&
         first.include?('Add gradle wrapper') && !first.include?('Changes since')
    abort "Expected the first release to list its history.\n#{first}"
  end

  latest = summaries.fetch('0.3.0')
  unless latest.start_with?("## Release notes for 0.3.0\n") && latest.include?('Changes since 0.2.0:') &&
         latest.include?('Merge pull request #6') && !latest.include?('Add gradle wrapper')
    abort "Expected release notes to list only changes since the previous release.\n#{latest}"
  end
end
