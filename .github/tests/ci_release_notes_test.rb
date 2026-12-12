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
  generate_notes = lambda do |tag, repository = root|
    File.write(summary_path, '')
    env = { 'RELEASE_TAG' => tag, 'GITHUB_STEP_SUMMARY' => summary_path, 'GITHUB_WORKSPACE' => root }
    output, status = Open3.capture2e(env, 'bash', '-e', '-c', notes_step.fetch('run'), chdir: repository)
    abort "Release notes failed for #{tag}.\n#{output}" unless status.success?

    File.read(summary_path)
  end

  first = generate_notes.call('0.1.0')
  unless first.start_with?("## Release notes for 0.1.0\n") &&
         first.include?('Add gradle wrapper') && !first.include?('Changes since')
    abort "Expected the first release to list its history.\n#{first}"
  end

  latest = generate_notes.call('0.3.0')
  unless latest.start_with?("## Release notes for 0.3.0\n") && latest.include?('Changes since 0.2.0:') &&
         latest.include?('Merge pull request #6') && !latest.include?('Add gradle wrapper')
    abort "Expected release notes to list only changes since the previous release.\n#{latest}"
  end

  git_directory = File.join(directory, 'fixture')
  Dir.mkdir(git_directory)
  git = lambda do |*arguments|
    output, status = Open3.capture2e('git', '-c', 'user.name=Release Test', '-c', 'user.email=test@example.com',
                                    *arguments, chdir: git_directory)
    abort "Git fixture setup failed.\n#{output}" unless status.success?
  end
  git.call('init', '--quiet')
  git.call('commit', '--no-gpg-sign', '--allow-empty', '-m', 'Prepare the previous release')
  git.call('tag', '--no-sign', '0.3.0')
  git.call('commit', '--no-gpg-sign', '--allow-empty', '-m', 'Add changes before the invalid tag')
  git.call('tag', '--no-sign', '0.3.1-01')
  git.call('commit', '--no-gpg-sign', '--allow-empty', '-m', 'Prepare the next release')
  git.call('tag', '--no-sign', '0.4.0')

  summary = generate_notes.call('0.4.0', git_directory)
  unless summary.include?('Changes since 0.3.0:') && summary.include?('Add changes before the invalid tag') &&
         summary.include?('Prepare the next release') && !summary.include?('Prepare the previous release')
    abort "Expected release notes to skip the invalid tag and include both commits.\n#{summary}"
  end
end
